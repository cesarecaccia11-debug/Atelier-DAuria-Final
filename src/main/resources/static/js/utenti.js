import { leggiCsrf, leggiSessione, terminaSessione } from "./sessione.js";

const API = "/api/utenti";
const JSON_API = "application/vnd.api+json";
const message = document.querySelector("#message");
const guestView = document.querySelector("#guest-view");
const accountView = document.querySelector("#account-view");

function mostraMessaggio(testo, tipo = "") {
    message.textContent = testo;
    message.className = `message ${tipo}`;
    message.hidden = !testo;
}

function attributi(form) {
    return Object.fromEntries(new FormData(form).entries());
}

async function richiesta(percorso, metodo, dati) {
    const headers = { Accept: JSON_API, "X-XSRF-TOKEN": await leggiCsrf() };
    if (dati !== undefined) {
        headers["Content-Type"] = JSON_API;
    }
    const response = await fetch(`${API}${percorso}`, {
        method: metodo,
        headers,
        credentials: "same-origin",
        body: dati === undefined ? undefined : JSON.stringify(dati)
    });
    if (response.status === 204) return null;
    const body = await response.json().catch(() => ({}));
    if (!response.ok) {
        const errore = body.errors?.[0];
        throw new Error(errore?.detail || errore?.title || "Operazione non riuscita.");
    }
    return body;
}

function mostraOspite() {
    guestView.hidden = false;
    accountView.hidden = true;
}

function mostraAmministratore() {
    guestView.hidden = true;
    accountView.hidden = false;
    document.querySelector("#profile-form").hidden = true;
    document.querySelector("#admin-note").hidden = false;
    document.querySelector("#deactivate-button").hidden = true;
    document.querySelector(".danger-zone").hidden = true;
    document.querySelector("#account-title").textContent = "Accesso amministratore";
}

function mostraCliente(profilo) {
    guestView.hidden = true;
    accountView.hidden = false;
    document.querySelector("#profile-form").hidden = false;
    document.querySelector("#admin-note").hidden = true;
    document.querySelector("#deactivate-button").hidden = false;
    document.querySelector(".danger-zone").hidden = false;
    document.querySelector("#account-title").textContent = `Ciao, ${profilo.nome}`;
    const form = document.querySelector("#profile-form");
    for (const [campo, valore] of Object.entries(profilo)) {
        if (form.elements[campo]) form.elements[campo].value = valore;
    }
    form.elements.nuovaPassword.value = "";
    form.elements.confermaNuovaPassword.value = "";
    form.elements.passwordCorrente.value = "";
}

async function caricaAccount() {
    const sessione = await leggiSessione();
    if (sessione?.ruolo === "CLIENTE") {
        mostraCliente(sessione);
    } else if (sessione?.ruolo === "AMMINISTRATORE") {
        mostraAmministratore();
    } else {
        mostraOspite();
    }
}

function tornaAllaHome(form) {
    form.reset();
    guestView.hidden = true;
    window.location.assign("/");
}

document.querySelector("#registration-form").addEventListener("submit", async event => {
    event.preventDefault();
    const form = event.currentTarget;
    const dati = attributi(form);
    dati.dataDiNascita = dati.dataDiNascita || null;
    try {
        await richiesta("/registrazione", "POST", {
            data: { type: "registrazioni", attributes: dati }
        });
        tornaAllaHome(form);
    } catch (errore) {
        mostraMessaggio(errore.message, "error");
    }
});

document.querySelector("#login-form").addEventListener("submit", async event => {
    event.preventDefault();
    const form = event.currentTarget;
    const dati = attributi(form);
    try {
        await richiesta("/login", "POST", {
            data: { type: "credenziali", attributes: dati }
        });
        tornaAllaHome(form);
    } catch (errore) {
        mostraMessaggio(errore.message, "error");
    }
});

document.querySelector("#profile-form").addEventListener("submit", async event => {
    event.preventDefault();
    const dati = attributi(event.currentTarget);
    dati.dataDiNascita = dati.dataDiNascita || null;
    dati.nuovaPassword ||= null;
    dati.confermaNuovaPassword ||= null;
    dati.passwordCorrente ||= null;
    try {
        const body = await richiesta("/me", "PUT", {
            data: { type: "clienti", attributes: dati }
        });
        mostraCliente(body.data.attributes);
        mostraMessaggio("Profilo aggiornato.", "success");
    } catch (errore) {
        mostraMessaggio(errore.message, "error");
    }
});

document.querySelector("#logout-button").addEventListener("click", async () => {
    try {
        await terminaSessione();
        mostraOspite();
        mostraMessaggio("Hai effettuato la disconnessione.", "success");
    } catch (errore) {
        mostraMessaggio(errore.message, "error");
    }
});

document.querySelector("#deactivate-button").addEventListener("click", async () => {
    if (!window.confirm("Vuoi disattivare il tuo account? Non potrai più accedere.")) return;
    try {
        await richiesta("/me", "DELETE");
        mostraOspite();
        mostraMessaggio("Account disattivato.", "success");
    } catch (errore) {
        mostraMessaggio(errore.message, "error");
    }
});

window.addEventListener("pageshow", async () => {
    guestView.hidden = accountView.hidden = true;
    try {
        await caricaAccount();
    } catch (errore) {
        mostraOspite();
        mostraMessaggio("Servizio momentaneamente non disponibile. Riprova più tardi.", "error");
    }
});
