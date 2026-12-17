export const stato = document.querySelector('#stato');
export const soldi = valore => new Intl.NumberFormat('it-IT',{style:'currency',currency:'EUR',maximumFractionDigits:4}).format(valore);
export function elemento(tag, testo) {
    const nodo = document.createElement(tag);
    nodo.textContent = testo;
    return nodo;
}
export async function api(percorso, metodo='GET', corpo) {
    const headers = {};
    if (metodo !== 'GET') {
        const token = await fetch('/api/utenti/csrf',{cache:'no-store'});
        if (!token.ok) throw Error('Accedi tramite il modulo Utenti per modificare i dati.');
        headers['X-XSRF-TOKEN'] = (await token.json()).data.attributes.token;
        headers['X-Atelier-Vendite'] = '1';
    }
    if (corpo) headers['Content-Type']='application/json';
    const risposta = await fetch('/api/vendite/'+percorso,{
        method:metodo, headers, body:corpo && JSON.stringify(corpo), cache:'no-store'
    });
    if (!risposta.ok) {
        const errore = await risposta.json().catch(()=>({}));
        throw Error(errore.messaggio || (risposta.status===401 ? 'Accedi per continuare.' : 'Richiesta non riuscita.'));
    }
    const testo = await risposta.text();
    return testo ? JSON.parse(testo) : null;
}
export async function esegui(azione) {
    try { stato.textContent=''; await azione(); }
    catch (errore) { stato.textContent=errore.message; }
}
