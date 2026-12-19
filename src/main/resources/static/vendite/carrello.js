import { api, elemento, soldi, stato } from "./api.js";
import { immagineProdotto } from "../js/immagine-prodotto.js";

const ospite = document.querySelector("#carrello-ospite");
const vuoto = document.querySelector("#carrello-vuoto");
const pieno = document.querySelector("#carrello-pieno");
const elenco = document.querySelector("#righe");
const totale = document.querySelector("#totale");
const riprova = document.querySelector("#riprova-carrello");

function mostra(sezione) {
    ospite.hidden = sezione !== ospite;
    vuoto.hidden = sezione !== vuoto;
    pieno.hidden = sezione !== pieno;
    riprova.hidden = true;
    if (pieno.hidden) elenco.replaceChildren();
}

function mostraErrore(errore) {
    if (errore.status === 401) {
        mostra(ospite);
        stato.textContent = "";
    } else {
        stato.textContent = errore.message;
    }
}

async function aggiorna() {
    try {
        const carrello = await api("carrello");
        if (!carrello.righe.length) {
            mostra(vuoto);
        } else {
            elenco.replaceChildren(...carrello.righe.map(creaRiga));
            totale.textContent = `Totale ${soldi(carrello.subtotale)}`;
            mostra(pieno);
        }
        stato.textContent = "";
    } catch (errore) {
        mostra(null);
        mostraErrore(errore);
        riprova.hidden = errore.status === 401 || errore.status === 403;
    }
}

function creaRiga(riga) {
    const { idVariante, prodotto, taglia, prezzo, immagine } = riga.variante;
    const articolo = document.createElement("article");
    articolo.className = "riga-carrello";
    const dettagli = document.createElement("div");
    dettagli.className = "dettagli-riga";
    dettagli.append(elemento("h2", prodotto), elemento("p", `Taglia ${taglia} · ${soldi(prezzo)} cad.`));

    const quantita = document.createElement("input");
    Object.assign(quantita, { type: "number", min: 1, step: 1, value: riga.quantita, required: true });
    const etichetta = elemento("label", "Quantità");
    quantita.setAttribute("aria-label", `Quantità ${prodotto}, taglia ${taglia}`);
    etichetta.append(quantita);
    const salva = elemento("button", "Aggiorna");
    const rimuovi = elemento("button", "Rimuovi");
    const comandi = document.createElement("div");
    comandi.className = "comandi-riga";
    comandi.append(etichetta, salva, rimuovi);
    const importo = elemento("strong", `Subtotale ${soldi(riga.importo)}`);
    articolo.append(immagineProdotto(immagine, "foto-carrello"), dettagli, comandi, importo);

    async function modifica(metodo, parametri = "") {
        salva.disabled = rimuovi.disabled = quantita.disabled = true;
        stato.textContent = "";
        try {
            await api(`carrello/${encodeURIComponent(idVariante)}${parametri}`, metodo);
            await aggiorna();
        } catch (errore) {
            mostraErrore(errore);
        } finally {
            salva.disabled = rimuovi.disabled = quantita.disabled = false;
        }
    }

    salva.addEventListener("click", () => {
        if (quantita.reportValidity()) modifica("PUT", `?quantita=${encodeURIComponent(quantita.value)}`);
    });
    rimuovi.addEventListener("click", () => modifica("DELETE"));
    return articolo;
}

riprova.addEventListener("click", aggiorna);
window.addEventListener("pageshow", () => {
    mostra(null);
    stato.textContent = "Caricamento…";
    return aggiorna();
});
