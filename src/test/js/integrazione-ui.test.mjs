import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { test } from "node:test";
import { createContext, SourceTextModule } from "node:vm";

const statici = new URL("../../main/resources/static/", import.meta.url);

test("il seed del catalogo ha 24 prodotti validi e il frontend li mostra senza troncare la lista", async () => {
    const sql = await readFile(new URL("../../../database/azure-editor/10_catalogo_completo_demo.sql", import.meta.url), "utf8");
    const righe = sql.split("INSERT @Prodotti VALUES")[1].split(";")[0].trim().split(/\r?\n/);
    const prodotti = righe.map(riga => {
        const campi = [...riga.matchAll(/N'((?:[^']|'')*)'|\b(NULL|\d+\.\d+)\b/g)]
            .map(([, testo, altro]) => testo === undefined ? (altro === "NULL" ? null : Number(altro))
                : testo.replaceAll("''", "'"));
        assert.equal(campi.length, 11);
        const [idProdotto, tipo, nome, descrizione, colore, materiale, immagine, prezzo, designer, stile, tipoAccessorio] = campi;
        const taglie = tipo === "ABITO" ? ["XS", "S", "M", "L", "XL", "XXL"] : ["UNICA"];
        return {idProdotto, tipo, nome, descrizione, colore, materiale, immagine, prezzo, designer, stile, tipoAccessorio,
            quantitaTotale: 6, varianti: taglie.map(taglia => ({taglia, idVariante: idProdotto + "-" + taglia,
                attiva: true, quantitaDisponibile: 6}))};
    });
    assert.equal(prodotti.length, 24);
    assert.equal(new Set(prodotti.map(p => p.idProdotto)).size, 24);
    assert.equal(new Set(prodotti.map(p => p.nome.toLowerCase())).size, 24);
    assert.equal(new Set(prodotti.map(p => p.immagine)).size, 24);
    assert.equal(prodotti.filter(p => p.tipo === "ABITO").length, 14);
    assert.equal(prodotti.filter(p => p.tipo === "ACCESSORIO").length, 10);
    assert.equal(prodotti.flatMap(p => p.varianti).length, 94);
    const seedPrecedente = await readFile(new URL("../../../database/azure-editor/09_popolamento_demo.sql", import.meta.url), "utf8");
    const idPrecedenti = [...seedPrecedente.matchAll(/\('(demo-[a-z-]+)',\s*N'(?:ABITO|ACCESSORIO)'/g)];
    assert.equal(idPrecedenti.length, 4);
    for (const [, id] of idPrecedenti) assert.ok(prodotti.some(p => p.idProdotto === id), id);
    assert.match(sql, /\('XS', 3\).*\('XXL', 2\), \('UNICA', 12\)/);
    assert.match(sql, /v\.IdProdotto = d\.IdProdotto AND v\.Taglia = d\.Taglia/);
    assert.match(sql, /@ConfermaCommit bit = 0/);
    assert.deepEqual([...sql.matchAll(/\bINSERT dbo\.(\w+)/g)].map(m => m[1]),
        ["Prodotto", "Abito", "Accessorio", "VarianteProdotto"]);
    assert.doesNotMatch(sql, /^\s*(?:UPDATE|DELETE|MERGE|ALTER|DROP)\b/im);
    for (const p of prodotti) {
        assert.match(p.idProdotto, /^[a-z0-9][a-z0-9-]{0,254}$/);
        assert.ok(Buffer.byteLength(p.nome) <= 16 && p.nome.trim() && p.prezzo > 0);
        assert.ok(p.descrizione.length <= 1000 && p.colore.length <= 100 && Buffer.byteLength(p.materiale) <= 200);
        if (p.tipo === "ABITO") assert.ok(p.designer && p.stile && p.tipoAccessorio === null);
        else assert.ok(p.designer === null && p.stile === null && p.tipoAccessorio);
        assert.match(p.immagine, /^\/images\/atelier\/[a-z0-9-]+\.jpg$/);
        const foto = await readFile(new URL(p.immagine.slice(1), statici));
        assert.deepEqual([...foto.subarray(0, 3)], [255, 216, 255], p.immagine);
    }

    const ricerca = nodo();
    ricerca.elements = { q: nodo() };
    const filtri = ["", "ABITO", "ACCESSORIO"].map(collezione => Object.assign(nodo(), {dataset: {collezione}}));
    const nodi = {"#ricerca-form": ricerca, "[data-collezione]": filtri};
    const esaurito = {...prodotti[0], quantitaTotale: 0};
    const origine = "http://localhost:8080";
    await carica("catalogo.js", nodi, async url => {
        assert.equal(url, "/api/catalogo?q=");
        return risposta([esaurito, ...prodotti.slice(1)]);
    }, {window: {location: {origin: origine}}});
    const attesaRendering = () => new Promise(resolve => setImmediate(resolve));
    await attesaRendering();
    const lista = nodi["#lista-prodotti"];
    assert.equal(lista.children.length, 24);
    assert.equal(nodi["#prodotti-evidenza"].children.length, 3);
    assert.equal(lista.children[0].children[1].children.at(-1).textContent, "Esaurito");
    for (const [i, scheda] of lista.children.entries()) {
        const p = prodotti[i];
        assert.equal(scheda.children[0].children[1].src, origine + p.immagine);
        const fondo = scheda.children[1].children[3];
        assert.equal(fondo.children[1].href, "/prodotto.html?id=" + p.idProdotto);
        assert.equal(fondo.children[0].textContent,
            new Intl.NumberFormat("it-IT", {style: "currency", currency: "EUR"}).format(p.prezzo));
    }
    filtri[1].emetti("click");
    await attesaRendering();
    assert.equal(lista.children.length, 14);
    filtri[2].emetti("click");
    await attesaRendering();
    assert.equal(lista.children.length, 10);

    for (const p of prodotti) {
        const dati = p.idProdotto === esaurito.idProdotto ? {
            ...esaurito, varianti: p.varianti.map(v => ({...v, quantitaDisponibile: 0}))
        } : p;
        const dettagli = {};
        await carica("prodotto.js", dettagli, async url => {
            assert.equal(url, "/api/catalogo/" + p.idProdotto);
            return risposta(dati);
        }, {window: {location: {origin: origine}}, location: {search: "?id=" + p.idProdotto}});
        await attesaRendering();
        const [visuale, info] = dettagli["#dettaglio-prodotto"].children;
        assert.equal(visuale.children[1].src, origine + p.immagine);
        assert.equal(info.children[1].textContent, p.nome);
        const form = info.children.find(elemento => elemento.tag === "form");
        if (dati.quantitaTotale === 0) {
            assert.equal(form, undefined);
            assert.ok(info.children.find(elemento => elemento.tag === "ul").children
                .every(riga => riga.children[1].textContent === "Esaurito"));
            continue;
        }
        assert.deepEqual(form.children[0].children[0].options.map(option => option.value),
            ["", ...p.varianti.map(v => v.idVariante)]);
    }
});

function nodo() {
    const eventi = new Map();
    return {
        hidden: true,
        value: "",
        options: [],
        addEventListener(tipo, gestore) { eventi.set(tipo, gestore); },
        emetti(tipo, dati) { return eventi.get(tipo)(dati); },
        classList: { toggle() {} },
        setAttribute(nome, valore) { this[nome] = valore; },
        setCustomValidity(testo) { this.errore = testo; },
        append(...figli) { this.figli = (this.figli || []).concat(figli); },
        get children() { return this.figli || []; },
        replaceChildren(...options) { this.options = this.figli = options; this.value = ""; },
        reportValidity() { return true; },
        focus() { this.focalizzato = true; },
        add(option) { this.options.push(option); }
    };
}

function risposta(json, status = 200) {
    return { status, ok: status < 400, json: async () => json, text: async () => JSON.stringify(json) };
}

async function carica(percorso, nodi, fetch, ambiente = {}) {
    const pagina = nodo();
    const context = createContext({
        document: {
            querySelector: selettore => nodi[selettore] ??= nodo(),
            querySelectorAll: selettore => nodi[selettore] ?? [],
            getElementById: id => nodi[`#${id}`] ??= nodo(),
            createElement: tag => Object.assign(nodo(), { tag })
        },
        window: pagina, fetch, URL, URLSearchParams, AbortController,
        Option: function (text, value) { Object.assign(this, { text, value }); },
        ...ambiente
    });
    const cache = new Map();
    async function moduloLocale(url) {
        if (!cache.has(url.href)) {
            cache.set(url.href, new SourceTextModule(await readFile(url, "utf8"), { context, identifier: url.href }));
        }
        return cache.get(url.href);
    }
    const modulo = await moduloLocale(new URL(percorso, statici));
    await modulo.link((importato, origine) => moduloLocale(importato.startsWith("/")
        ? new URL(importato.slice(1), statici) : new URL(importato, origine.identifier)));
    await modulo.evaluate();
    return pagina;
}

test("la navigazione riflette i ruoli restituiti da /me e il logout", async () => {
    let sessione = null;
    const nodi = {};
    const pagina = await carica("js/home-account.js", nodi, async (url, opzioni) => {
        if (url.endsWith("/me")) {
            return sessione ? risposta({ data: { attributes: sessione } }) : risposta({}, 401);
        }
        if (url.endsWith("/csrf")) return risposta({ data: { attributes: { token: "test-csrf" } } });
        assert.equal(url, "/api/utenti/logout");
        assert.equal(opzioni.method, "POST");
        assert.equal(opzioni.headers["X-XSRF-TOKEN"], "test-csrf");
        sessione = null;
        return risposta(null, 204);
    });
    const visibile = selettore => !nodi[selettore].hidden;
    await pagina.emetti("pageshow");
    assert.equal(visibile("#account-ospite"), true);
    assert.equal(visibile("#link-admin"), false);
    assert.equal(nodi["#stato-account"].textContent, "");

    sessione = { ruolo: "CLIENTE", nome: "Ada" };
    await pagina.emetti("pageshow");
    assert.equal(visibile("#account-ospite"), false);
    assert.equal(visibile("#link-profilo"), true);
    assert.equal(visibile("#link-admin"), false);
    assert.equal(nodi["#stato-account"].textContent, "Ciao, Ada");

    sessione = { ruolo: "AMMINISTRATORE" };
    await pagina.emetti("pageshow");
    assert.equal(visibile("#link-admin"), true);
    assert.equal(visibile("#account-autenticato"), true);
    assert.equal(visibile("#link-profilo"), false);
    await nodi["#esci-account"].emetti("click");
    assert.equal(visibile("#account-ospite"), true);
    assert.equal(visibile("#link-admin"), false);
});

for (const [id, endpoint, tipo] of [
    ["#login-form", "login", "credenziali"],
    ["#registration-form", "registrazione", "registrazioni"]
]) {
    test(`${endpoint} nasconde i moduli e torna alla homepage`, async () => {
        const form = nodo();
        let reset = false;
        form.reset = () => { reset = true; };
        form.reportValidity = () => true;
        const nodi = { [id]: form };
        const pagina = await carica("js/utenti.js", nodi, async (url, opzioni) => {
            if (url.endsWith("/me")) return risposta({}, 401);
            if (url.endsWith("/csrf")) return risposta({ data: { attributes: { token: "test-csrf" } } });
            assert.equal(url, `/api/utenti/${endpoint}`);
            assert.equal(JSON.parse(opzioni.body).data.type, tipo);
            return risposta({ data: {} }, endpoint === "login" ? 200 : 201);
        }, { FormData: function () { return new Map([["email", "test@example.invalid"]]); } });
        let destinazione;
        pagina.location = { assign: url => { destinazione = url; } };
        await pagina.emetti("pageshow");
        assert.equal(nodi["#guest-view"].hidden, false);
        const evento = { currentTarget: form, preventDefault() {} };
        const invio = form.emetti("submit", evento);
        evento.currentTarget = null;
        await invio;
        assert.equal(reset, true);
        assert.equal(nodi["#guest-view"].hidden, true);
        assert.equal(destinazione, "/");
    });
}

test("registrazione mostra il disallineamento e l’occhio preserva il testo", async () => {
    const password = Object.assign(nodo(), { type: "password", value: "Esempio7!" });
    const conferma = Object.assign(nodo(), { value: "Diversa7!" });
    const occhio = nodo();
    occhio.getAttribute = () => "password-reg";
    const nodi = {
        "#password-reg": password, "#conferma-password-reg": conferma, ".occhio-password": [occhio]
    };
    await carica("js/utenti.js", nodi, async () => { throw new Error("Non è attesa una richiesta"); });
    conferma.emetti("input");
    assert.equal(conferma.errore, "Le password inserite non coincidono.");
    assert.equal(nodi["#errore-conferma-password"].hidden, false);
    occhio.emetti("click");
    assert.equal(password.type, "text");
    assert.equal(password.value, "Esempio7!");
    assert.equal(occhio["aria-pressed"], "true");
    conferma.value = password.value;
    conferma.emetti("input");
    assert.equal(conferma.errore, "");
    assert.equal(nodi["#errore-conferma-password"].hidden, true);
    password.value = conferma.value = "debole123";
    password.emetti("input");
    assert.match(password.errore, /maiuscola/);
});

test("carrello mostra solo lo stato restituito dal server", async () => {
    const nodi = {};
    let attesa = risposta({}, 401);
    const pagina = await carica("vendite/carrello.js", nodi, async url => {
        assert.equal(url, "/api/vendite/carrello");
        return attesa;
    });
    async function verifica(stato) {
        await pagina.emetti("pageshow");
        for (const nome of ["ospite", "vuoto", "pieno"]) {
            assert.equal(nodi[`#carrello-${nome}`].hidden, nome !== stato);
        }
    }
    await verifica("ospite");
    attesa = risposta({ righe: [], subtotale: 0 });
    await verifica("vuoto");
    attesa = risposta({ righe: [{ variante: { idVariante: "demo-m", prodotto: "Abito", taglia: "M", prezzo: 20 },
        quantita: 2, importo: 40 }], subtotale: 40 });
    await verifica("pieno");
    assert.match(nodi["#totale"].textContent, /40,00/);
    attesa = risposta({}, 401);
    await verifica("ospite");
    assert.equal(nodi["#righe"].options.length, 0);
});

test("scheda prodotto aggiunge solo la variante selezionata al carrello", async () => {
    const nodi = {};
    let invio;
    await carica("prodotto.js", nodi, async (url, opzioni) => {
        if (url === "/api/catalogo/demo-abito-ambra") {
            return risposta({ nome: "Abito Ambra", tipo: "ABITO", prezzo: 279, varianti: [
                { idVariante: "demo-abito-ambra-M", taglia: "M", quantitaDisponibile: 3, attiva: true },
                { idVariante: "demo-abito-ambra-L", taglia: "L", quantitaDisponibile: 0, attiva: true }
            ] });
        }
        if (url === "/api/utenti/csrf") return risposta({ data: { attributes: { token: "test-csrf" } } });
        invio = { url, opzioni };
        return { status: 200, ok: true, text: async () => "" };
    }, { location: { search: "?id=demo-abito-ambra" } });
    await new Promise(resolve => setImmediate(resolve));
    const info = nodi["#dettaglio-prodotto"].children[1];
    const form = info.children.find(elemento => elemento.tag === "form");
    const [selezione, quantita, pulsante] = form.children;
    const taglia = selezione.children[0];
    assert.deepEqual(taglia.options.map(opzione => opzione.value), ["", "demo-abito-ambra-M"]);
    assert.equal(pulsante.disabled, true);
    taglia.value = "demo-abito-ambra-M";
    taglia.emetti("change");
    quantita.children[0].value = 2;
    await form.emetti("submit", { preventDefault() {} });
    assert.equal(invio.url, "/api/vendite/carrello/demo-abito-ambra-M?quantita=2");
    assert.equal(invio.opzioni.method, "POST");
    assert.equal(invio.opzioni.headers["X-XSRF-TOKEN"], "test-csrf");
});

test("l'orario segue la data, mostra le fasce occupate e usa la sede unica", async () => {
    const form = nodo();
    const modifica = nodo();
    const invia = nodo();
    form.elements = { data: nodo(), ora: nodo(), nota: nodo() };
    modifica.elements = { data: nodo(), ora: nodo() };
    form.querySelector = selettore => selettore === ".fasce" ? nodo() : invia;
    modifica.querySelector = () => nodo();
    const nodi = { "#prenotazione": form, "#modifica": modifica };
    let prenotazione;
    await carica("appuntamenti/appuntamenti.js", nodi, async (url, opzioni) => {
        if (url === "api/sessione") return risposta({ meta: { ruolo: "CLIENTE" } });
        if (url === "/api/utenti/csrf") return risposta({ data: { attributes: { token: "test-csrf" } } });
        if (url.startsWith("api/disponibilita?")) {
            const parametri = new URLSearchParams(url.split("?")[1]);
            assert.equal(parametri.has("sede"), false);
            assert.equal(opzioni.cache, "no-store");
            const orari = parametri.get("data") === "2099-01-05" ? ["10:30:00"] : [];
            const occupati = orari.length || parametri.get("data") === "2099-01-06" ? ["10:00:00"] : [];
            return risposta({ data: { attributes: { orari, occupati } } });
        }
        assert.equal(url, "api/prenotazioni");
        if (opzioni.method === "POST") {
            prenotazione = JSON.parse(opzioni.body).data.attributes;
            return risposta({ data: { id: "1", attributes: {
                sede: "Sede di prova", dataOra: "2099-01-05T10:30:00"
            } } }, 201);
        }
        return risposta({ data: [] });
    }, {
        FormData: function (form) {
            return Object.entries(form.elements).map(([nome, campo]) => [nome, campo.value]);
        }
    });
    // Attendi l'inizializzazione asincrona della pagina.
    await new Promise(resolve => setImmediate(resolve));
    const { data, ora } = form.elements;
    assert.equal(ora.options[0].text, "Seleziona prima una data");
    assert.equal(invia.disabled, true);

    data.value = "2099-01-12";
    await data.emetti("change");
    assert.equal(ora.options[0].text, "Nessuna fascia oraria disponibile");
    assert.equal(ora.disabled, true);

    data.value = "2099-01-06";
    await data.emetti("change");
    assert.equal(ora.disabled, false);
    assert.equal(ora.options[1].disabled, true);
    assert.equal(invia.disabled, true);

    data.value = "2099-01-05";
    await data.emetti("change");
    assert.equal(ora.options[0].text, "Scegli una fascia oraria");
    assert.equal(ora.options[1].text, "10:00 · Occupata");
    assert.equal(ora.options[1].disabled, true);
    assert.equal(ora.options[2].text, "10:30");
    assert.equal(invia.disabled, true);
    ora.value = ora.options[2].value;
    ora.emetti("change");
    assert.equal(invia.disabled, false);
    await form.emetti("submit", { preventDefault() {} });
    assert.deepEqual(prenotazione, { data: "2099-01-05", ora: "10:30:00", nota: "" });
});

test("il checkout mostra il carrello reale, rivede la consegna e conferma l'ordine", async () => {
    const consegna = {
        destinatario: "Ada Demo", indirizzo: "Via di prova", numeroCivico: "7", cap: "00100",
        comune: "Roma", provincia: "RM", telefono: "06000000"
    };
    const form = nodo();
    form.elements = { destinatario: nodo() };
    const nodi = { "#consegna": form };
    let invio;
    const pagina = await carica("vendite/checkout.js", nodi, async (url, opzioni) => {
        if (url.endsWith("/carrello")) {
            return risposta({ righe: [{ quantita: 2, variante: { prodotto: "Abito Ambra", taglia: "M" },
                importo: 558 }], subtotale: 558 });
        }
        if (url === "/api/utenti/csrf") return risposta({ data: { attributes: { token: "test-csrf" } } });
        assert.equal(url, "/api/vendite/checkout");
        assert.equal(opzioni.method, "POST");
        assert.equal(opzioni.headers["X-XSRF-TOKEN"], "test-csrf");
        invio = JSON.parse(opzioni.body);
        return risposta({ idOrdine: 42, messaggio: "Ordine confermato." }, 201);
    }, { FormData: function () { return Object.entries(consegna); } });

    await pagina.emetti("pageshow");
    assert.equal(form.hidden, false);
    assert.equal(nodi["#ordine"].hidden, false);
    assert.equal(nodi["#articoli-ordine"].children[0].children[0].textContent, "2 × Abito Ambra · M");
    assert.match(nodi["#subtotale-ordine"].textContent, /558,00/);
    await form.onsubmit({ preventDefault() {} });
    assert.equal(form.hidden, true);
    assert.equal(nodi["#riepilogo"].hidden, false);
    assert.equal(nodi["#dati"].children[3].textContent, "Via di prova 7");
    assert.equal(invio, undefined);
    nodi["#modifica"].onclick();
    assert.equal(form.hidden, false);
    assert.equal(form.elements.destinatario.focalizzato, true);
    await form.onsubmit({ preventDefault() {} });
    await nodi["#conferma"].onclick();
    assert.deepEqual(invio, consegna);
    assert.equal(nodi["#ordine"].hidden, true);
    assert.equal(nodi["#stato"].children.at(-1).href, "ordini.html?id=42");
    assert.equal(nodi.h1.textContent, "Conferma ordine");
});
