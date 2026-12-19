import {leggiCsrf} from '../js/sessione.js';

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
        headers['X-XSRF-TOKEN'] = await leggiCsrf();
        headers['X-Atelier-Vendite'] = '1';
    }
    if (corpo) headers['Content-Type']='application/json';
    let risposta;
    try {
        risposta = await fetch('/api/vendite/'+percorso,{
            method:metodo, headers, body:corpo && JSON.stringify(corpo), cache:'no-store'
        });
    } catch {
        throw new Error('Connessione non disponibile. Riprova tra poco.');
    }
    if (!risposta.ok) {
        const errore = await risposta.json().catch(()=>({}));
        const messaggio = errore.messaggio || (risposta.status===401 ? 'Accedi per continuare.' :
            risposta.status===403 ? 'Questa operazione è riservata ai clienti.' : 'Richiesta non riuscita.');
        throw Object.assign(new Error(messaggio), {status: risposta.status});
    }
    const testo = await risposta.text();
    return testo ? JSON.parse(testo) : null;
}
export async function esegui(azione) {
    try { stato.textContent=''; await azione(); }
    catch (errore) { stato.textContent=errore.message; }
}
