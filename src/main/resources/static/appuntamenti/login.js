"use strict";

const avviso = document.querySelector("#avviso-accesso");
if (new URLSearchParams(location.search).has("error")) {
    avviso.textContent = "Accesso non riuscito. Verifica le credenziali o riprova più tardi.";
    avviso.hidden = false;
}

async function preparaAccesso() {
    try {
        const risposta = await fetch("api/csrf", {headers: {Accept: "application/vnd.api+json"}});
        if (!risposta.ok) {
            throw new Error();
        }
        const {meta} = await risposta.json();
        const campo = document.querySelector("#token-accesso");
        campo.name = meta.parameterName;
        campo.value = meta.token;
        document.querySelector("button[type=submit]").disabled = false;
    } catch {
        avviso.textContent = "Accesso non disponibile. Ricarica la pagina per riprovare.";
        avviso.hidden = false;
    }
}

preparaAccesso();
