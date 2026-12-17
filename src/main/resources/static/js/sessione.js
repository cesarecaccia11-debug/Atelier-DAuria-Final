export async function leggiSessione() {
    const risposta = await fetch("/api/utenti/me", { cache: "no-store" });
    if (risposta.status === 401) return null;
    if (!risposta.ok) throw new Error("Impossibile verificare lo stato dell’account.");
    return (await risposta.json()).data.attributes;
}

export async function leggiCsrf() {
    const risposta = await fetch("/api/utenti/csrf", { cache: "no-store" });
    if (!risposta.ok) throw new Error("Impossibile ottenere il token di sicurezza.");
    return (await risposta.json()).data.attributes.token;
}

export async function terminaSessione() {
    const risposta = await fetch("/api/utenti/logout", {
        method: "POST",
        headers: { "X-XSRF-TOKEN": await leggiCsrf() }
    });
    if (!risposta.ok) throw new Error("Impossibile uscire dall’account.");
}
