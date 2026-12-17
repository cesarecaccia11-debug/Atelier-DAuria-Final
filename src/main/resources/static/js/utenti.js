const API = "/api/utenti";
const JSON_API = "application/vnd.api+json";
const message = document.querySelector("#message");
const guestView = document.querySelector("#guest-view");
const accountView = document.querySelector("#account-view");
let csrfToken = "";
let ruoloCorrente = "";

function mostraMessaggio(testo, tipo = "") {
    message.textContent = testo;
    message.className = `message ${tipo}`;
    message.hidden = !testo;
}

function attributi(form) {
    return Object.fromEntries(new FormData(form).entries());
}

async function richiesta(percorso, metodo = "GET", dati = undefined) {
    const headers = { Accept: JSON_API };
    if (dati !== undefined) {
        headers["Content-Type"] = JSON_API;
        headers["X-XSRF-TOKEN"] = csrfToken;
    } else if (!["GET", "HEAD", "OPTIONS"].includes(metodo)) {
        headers["X-XSRF-TOKEN"] = csrfToken;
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

async function aggiornaCsrf() {
    const body = await richiesta("/csrf");
    csrfToken = body.data.attributes.token;
}

function mostraOspite() {
    guestView.hidden = false;
    accountView.hidden = true;
    ruoloCorrente = "";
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
    try {
        const body = await richiesta("/me");
        mostraCliente(body.data.attributes);
    } catch (errore) {
        if (/401|autenticazione/i.test(errore.message)) {
            mostraOspite();
            return;
        }
        // Il profilo cliente restituisce 403 a un amministratore autenticato.
        if (errore.message.toLowerCase().includes("autorizzata")) {
            mostraAmministratore();
            return;
        }
        mostraOspite();
        mostraMessaggio(errore.message, "error");
    }
}

document.querySelector("#registration-form").addEventListener("submit", async event => {
    event.preventDefault();
    const dati = attributi(event.currentTarget);
    dati.dataDiNascita = dati.dataDiNascita || null;
    try {
        const body = await richiesta("/registrazione", "POST", {
            data: { type: "registrazioni", attributes: dati }
        });
        mostraMessaggio("Account creato. Hai effettuato l'accesso.", "success");
        mostraCliente(body.data.attributes);
        event.currentTarget.reset();
    } catch (errore) {
        mostraMessaggio(errore.message, "error");
    }
});

document.querySelector("#login-form").addEventListener("submit", async event => {
    event.preventDefault();
    const dati = attributi(event.currentTarget);
    try {
        const body = await richiesta("/login", "POST", {
            data: { type: "credenziali", attributes: dati }
        });
        ruoloCorrente = body.data.attributes.ruolo;
        event.currentTarget.reset();
        mostraMessaggio("Accesso riuscito.", "success");
        if (ruoloCorrente === "CLIENTE") await caricaAccount();
        else mostraAmministratore();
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
        await richiesta("/logout", "POST");
        await aggiornaCsrf();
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
        await aggiornaCsrf();
        mostraOspite();
        mostraMessaggio("Account disattivato.", "success");
    } catch (errore) {
        mostraMessaggio(errore.message, "error");
    }
});

(async () => {
    try {
        await aggiornaCsrf();
        await caricaAccount();
    } catch (errore) {
        mostraOspite();
        mostraMessaggio("Servizio momentaneamente non disponibile. Riprova più tardi.", "error");
    }
})();
