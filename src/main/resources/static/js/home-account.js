import { leggiSessione, terminaSessione } from "./sessione.js";

const ospite = document.querySelector("#account-ospite");
const autenticato = document.querySelector("#account-autenticato");
const amministrazione = document.querySelector("#link-admin");
const profilo = document.querySelector("#link-profilo");
const stato = document.querySelector("#stato-account");
const esci = document.querySelector("#esci-account");

async function aggiornaAccount() {
    // Durante il controllo, anche al ritorno dalla cronologia, nascondi le azioni della sessione precedente.
    ospite.hidden = autenticato.hidden = amministrazione.hidden = profilo.hidden = true;
    stato.textContent = "";
    try {
        const sessione = await leggiSessione();
        const cliente = sessione?.ruolo === "CLIENTE";
        const admin = sessione?.ruolo === "AMMINISTRATORE";
        ospite.hidden = sessione !== null;
        autenticato.hidden = !cliente && !admin;
        amministrazione.hidden = !admin;
        profilo.hidden = !cliente;
        if (cliente) stato.textContent = `Ciao, ${sessione.nome}`;
        if (admin) stato.textContent = "Accesso amministratore";
    } catch (errore) {
        stato.textContent = errore.message;
    }
}

esci.addEventListener("click", async () => {
    esci.disabled = true;
    try {
        await terminaSessione();
        await aggiornaAccount();
    } catch (errore) {
        stato.textContent = errore.message;
    } finally {
        esci.disabled = false;
    }
});

window.addEventListener("pageshow", aggiornaAccount);
