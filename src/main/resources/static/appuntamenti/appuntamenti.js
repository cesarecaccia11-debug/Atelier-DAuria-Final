"use strict";

const tipoJson = "application/vnd.api+json";
const elemento = selettore => document.querySelector(selettore);
const esito = elemento("#esito");
const esitoElenco = elemento("#esito-elenco");
const lista = elemento("#elenco");
const prenotazione = elemento("#prenotazione");
const modifica = elemento("#modifica");
const dialogo = elemento("#spostamento");
const chiudiSpostamento = elemento("#chiudi-spostamento");
const esitoSpostamento = elemento("#esito-spostamento");
const formatoData = new Intl.DateTimeFormat("it-IT", {
    dateStyle: "long", timeStyle: "short", timeZone: "UTC"
});

let csrf;
let amministratore;
let daSpostare;

function mostra(messaggio, destinazione = esito, errore = false) {
    destinazione.textContent = messaggio;
    destinazione.classList.toggle("errore", errore);
}

async function api(percorso, metodo = "GET", data, signal) {
    const headers = {Accept: tipoJson};
    const opzioni = {method: metodo, headers, signal};
    if (data) {
        headers["Content-Type"] = tipoJson;
        headers[csrf.headerName] = csrf.token;
        opzioni.body = JSON.stringify({data});
    }
    const risposta = await fetch(`api/${percorso}`, opzioni);
    if (risposta.status === 401) {
        location.assign("login.html");
        throw new Error("Accedi di nuovo per continuare.");
    }
    const documento = await risposta.json().catch(() => null);
    if (!risposta.ok || !documento) {
        const errore = new Error(documento?.errors?.[0]?.detail ??
            (risposta.status === 403 ? "Operazione non autorizzata. Ricarica la pagina." :
                "Operazione non disponibile. Riprova tra poco."));
        errore.codice = documento?.errors?.[0]?.code;
        throw errore;
    }
    return documento;
}

function aggiornaFasce(form, leggiSede) {
    const data = form.elements.data;
    const ora = form.elements.ora;
    const invia = form.querySelector("button[type=submit]");
    const messaggio = form.querySelector(".fasce");
    let ricerca;
    let salvataggio = false;

    function aggiornaPulsante() {
        invia.disabled = salvataggio || ora.disabled || !ora.value;
    }

    function resetFasce(testo) {
        ora.replaceChildren(new Option(testo, ""));
        ora.disabled = true;
        mostra("", messaggio);
        aggiornaPulsante();
    }

    async function carica() {
        ricerca?.abort();
        const sede = leggiSede();
        if (!sede || !data.value) {
            resetFasce("Scegli sede e data");
            return;
        }

        const questaRicerca = new AbortController();
        ricerca = questaRicerca;
        resetFasce("Caricamento…");
        const parametri = new URLSearchParams({sede, data: data.value});
        try {
            const documento = await api(`disponibilita?${parametri}`, "GET", undefined, questaRicerca.signal);
            if (questaRicerca.signal.aborted) {
                return;
            }
            const orari = documento.data.attributes.orari;
            resetFasce(orari.length ? "Scegli un orario" : "Nessuna fascia libera");
            for (const valore of orari) {
                ora.add(new Option(valore.slice(0, 5), valore));
            }
            ora.disabled = !orari.length;
            if (ora.disabled) {
                mostra("Scegli un’altra data per vedere le fasce libere.", messaggio);
            }
        } catch (errore) {
            if (!questaRicerca.signal.aborted) {
                resetFasce("Fasce non disponibili");
                mostra(errore.message, messaggio, true);
            }
        }
    }

    data.addEventListener("change", carica);
    form.elements.sede?.addEventListener("change", carica);
    ora.addEventListener("change", aggiornaPulsante);

    return {
        carica,
        salva(inCorso) {
            salvataggio = inCorso;
            data.disabled = inCorso;
            if (form.elements.sede) {
                form.elements.sede.disabled = inCorso;
            }
            aggiornaPulsante();
        }
    };
}

const fasceCliente = aggiornaFasce(prenotazione, () => prenotazione.elements.sede.value);
const fasceAdmin = aggiornaFasce(modifica, () => daSpostare?.attributes.sede);

function testo(tag, contenuto, classe) {
    const nodo = document.createElement(tag);
    nodo.textContent = contenuto;
    if (classe) {
        nodo.className = classe;
    }
    return nodo;
}

function dataOraLocale(valore) {
    return formatoData.format(new Date(`${valore}Z`));
}

function riga(appuntamento) {
    const dati = appuntamento.attributes;
    const annullato = dati.stato === "ANNULLATO";
    const voce = testo("li", "", "riga");
    const titolo = testo("div", "", "riga-titolo");
    titolo.append(testo("strong", dati.sede),
        testo("span", annullato ? "Annullato" : "Confermato", annullato ? "stato annullato" : "stato"));
    voce.append(titolo, testo("p", dataOraLocale(dati.dataOra)));
    if (amministratore) {
        voce.append(testo("p", `Cliente #${dati.idCliente}`));
    }
    if (dati.nota) {
        voce.append(testo("p", dati.nota));
    }
    if (!annullato) {
        const azione = testo("button", amministratore ? "Sposta" : "Annulla prenotazione", "secondario");
        azione.type = "button";
        azione.addEventListener("click", () => {
            if (amministratore) {
                apriSpostamento(appuntamento);
            } else {
                annulla(appuntamento, azione);
            }
        });
        voce.append(azione);
    }
    return voce;
}

async function caricaElenco() {
    try {
        const documento = await api(amministratore ? "agenda" : "prenotazioni");
        lista.replaceChildren(...documento.data.map(riga));
        mostra(documento.data.length ? "" : "Nessun appuntamento registrato.", esitoElenco);
    } catch (errore) {
        mostra(errore.message, esitoElenco, true);
    }
}

function risorsa(attributes, id) {
    return {type: "appuntamenti", id, attributes};
}

prenotazione.addEventListener("submit", async evento => {
    evento.preventDefault();
    const {sede, data, ora, nota} = Object.fromEntries(new FormData(prenotazione));
    if (!sede || !data || !ora) {
        return;
    }
    fasceCliente.salva(true);
    mostra("");
    try {
        const {data: conferma} = await api("prenotazioni", "POST", risorsa({sede, data, ora, nota}));
        mostra(`Prenotazione #${conferma.id} confermata · ${conferma.attributes.sede}, ${dataOraLocale(conferma.attributes.dataOra)}.`);
        prenotazione.elements.nota.value = "";
        await Promise.all([caricaElenco(), fasceCliente.carica()]);
    } catch (errore) {
        mostra(errore.message, esito, true);
        if (errore.codice === "FASCIA_OCCUPATA") {
            await fasceCliente.carica();
        }
    } finally {
        fasceCliente.salva(false);
    }
});

async function annulla(appuntamento, pulsante) {
    const dati = appuntamento.attributes;
    if (!window.confirm(`Annullare l’appuntamento del ${dataOraLocale(dati.dataOra)} presso ${dati.sede}?`)) {
        return;
    }
    pulsante.disabled = true;
    mostra("");
    try {
        await api(`prenotazioni/${appuntamento.id}`, "PATCH", risorsa({stato: "ANNULLATO"}, appuntamento.id));
        mostra("Prenotazione annullata. La fascia è tornata disponibile.");
        await Promise.all([caricaElenco(), fasceCliente.carica()]);
    } catch (errore) {
        mostra(errore.message, esito, true);
    } finally {
        pulsante.disabled = false;
    }
}

function apriSpostamento(appuntamento) {
    daSpostare = appuntamento;
    const dati = appuntamento.attributes;
    mostra(`${dati.sede} · ${dataOraLocale(dati.dataOra)}`, elemento("#dettaglio-spostamento"));
    mostra("", esitoSpostamento);
    modifica.elements.data.value = dati.dataOra.slice(0, 10);
    dialogo.showModal();
    fasceAdmin.carica();
}

chiudiSpostamento.addEventListener("click", () => dialogo.close());
dialogo.addEventListener("cancel", evento => {
    if (chiudiSpostamento.disabled) {
        evento.preventDefault();
    }
});
modifica.addEventListener("submit", async evento => {
    evento.preventDefault();
    const {data, ora} = Object.fromEntries(new FormData(modifica));
    if (!daSpostare || !data || !ora) {
        return;
    }
    const id = daSpostare.id;
    fasceAdmin.salva(true);
    chiudiSpostamento.disabled = true;
    try {
        const {data: aggiornato} = await api(`agenda/${id}`, "PATCH", risorsa({data, ora}, id));
        dialogo.close();
        mostra(`Appuntamento #${id} spostato al ${dataOraLocale(aggiornato.attributes.dataOra)}.`);
        await caricaElenco();
    } catch (errore) {
        mostra(errore.message, esitoSpostamento, true);
        if (errore.codice === "FASCIA_OCCUPATA") {
            await fasceAdmin.carica();
        }
    } finally {
        chiudiSpostamento.disabled = false;
        fasceAdmin.salva(false);
    }
});

async function avvia() {
    try {
        const [sessione, token] = await Promise.all([api("sessione"), api("csrf")]);
        csrf = token.meta;
        const uscita = elemento("#token-uscita");
        uscita.name = csrf.parameterName;
        uscita.value = csrf.token;
        elemento("#uscita").hidden = false;

        amministratore = sessione.meta.ruolo === "AMMINISTRATORE";
        if (amministratore) {
            elemento("#titolo").textContent = "Agenda appuntamenti";
            elemento("#titolo-elenco").textContent = "Tutte le prenotazioni";
            elemento("#nuova").hidden = true;
            elemento("#agenda").classList.add("solo-elenco");
        }
        elemento("#agenda").hidden = false;
        const caricamentoElenco = caricaElenco();
        if (!amministratore) {
            const sedi = await api("sedi");
            for (const sede of sedi.data) {
                prenotazione.elements.sede.add(new Option(sede.attributes.nome, sede.id));
            }
            prenotazione.elements.sede.disabled = !sedi.data.length;
            if (!sedi.data.length) {
                mostra("Le sedi non sono ancora configurate.");
            }
        }
        await caricamentoElenco;
    } catch (errore) {
        mostra(errore.message, esito, true);
    }
}

avvia();
