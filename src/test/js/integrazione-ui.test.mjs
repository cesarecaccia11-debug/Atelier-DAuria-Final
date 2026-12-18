import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { test } from "node:test";
import { createContext, SourceTextModule } from "node:vm";

const statici = new URL("../../main/resources/static/", import.meta.url);

function nodo() {
    const eventi = new Map();
    return {
        hidden: true,
        value: "",
        options: [],
        addEventListener(tipo, gestore) { eventi.set(tipo, gestore); },
        emetti(tipo, dati) { return eventi.get(tipo)(dati); },
        classList: { toggle() {} },
        replaceChildren(...options) { this.options = options; this.value = ""; },
        add(option) { this.options.push(option); }
    };
}

function risposta(json, status = 200) {
    return { status, ok: status < 400, json: async () => json };
}

async function carica(percorso, nodi, fetch, ambiente = {}) {
    const pagina = nodo();
    const context = createContext({
        document: { querySelector: selettore => nodi[selettore] ??= nodo() },
        window: pagina, fetch, URLSearchParams, AbortController,
        Option: function (text, value) { Object.assign(this, { text, value }); },
        ...ambiente
    });
    const sorgente = await readFile(new URL(percorso, statici), "utf8");
    const modulo = new SourceTextModule(sorgente, { context });
    await modulo.link(async () => new SourceTextModule(
        await readFile(new URL("js/sessione.js", statici), "utf8"), { context }));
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

test("l'orario segue la data e la prenotazione non trasmette una sede", async () => {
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
            const orari = parametri.get("data") === "2099-01-05" ? ["10:30:00"] : [];
            return risposta({ data: { attributes: { orari } } });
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

    data.value = "2099-01-05";
    await data.emetti("change");
    assert.equal(ora.options[0].text, "Scegli una fascia oraria");
    assert.equal(ora.options[1].text, "10:30");
    assert.equal(invia.disabled, true);
    ora.value = ora.options[1].value;
    ora.emetti("change");
    assert.equal(invia.disabled, false);
    await form.emetti("submit", { preventDefault() {} });
    assert.deepEqual(prenotazione, { data: "2099-01-05", ora: "10:30:00", nota: "" });
});
