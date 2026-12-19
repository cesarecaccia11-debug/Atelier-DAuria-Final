import {api, elemento, esegui, soldi, stato} from './api.js';

const form = document.querySelector('#consegna');
const riepilogo = document.querySelector('#riepilogo');
const dati = document.querySelector('#dati');
const conferma = document.querySelector('#conferma');
const modifica = document.querySelector('#modifica');
const accesso = document.querySelector('#accesso-checkout');
const boxOrdine = document.querySelector('#ordine');
const articoli = document.querySelector('#articoli-ordine');
const subtotale = document.querySelector('#subtotale-ordine');
let consegna;
let ordineInviato = false;

function mostraCarrello(carrello) {
    articoli.replaceChildren();
    for (const {quantita, variante, importo} of carrello.righe) {
        const riga = elemento('li', '');
        riga.append(elemento('span', quantita + ' × ' + variante.prodotto + ' · ' + variante.taglia),
            elemento('strong', soldi(importo)));
        articoli.append(riga);
    }
    subtotale.textContent = soldi(carrello.subtotale);
    boxOrdine.hidden = !carrello.righe.length;
}

window.addEventListener('pageshow', async () => {
    if (ordineInviato) return;
    form.hidden = riepilogo.hidden = accesso.hidden = boxOrdine.hidden = true;
    try {
        const carrello = await api('carrello');
        mostraCarrello(carrello);
        form.hidden = boxOrdine.hidden;
        stato.textContent = form.hidden ? 'Il tuo carrello è vuoto.' : '';
    } catch (errore) {
        stato.textContent = errore.message;
        accesso.hidden = errore.status !== 401;
    }
});

form.onsubmit = event => {
    event.preventDefault();
    return esegui(async () => {
        const carrello = await api('carrello');
        mostraCarrello(carrello);
        if (!carrello.righe.length) {
            form.hidden = true;
            throw new Error('Il tuo carrello è vuoto.');
        }
        consegna = Object.fromEntries(new FormData(form));
        dati.replaceChildren();
        const {destinatario, indirizzo, numeroCivico, cap, comune, provincia, telefono} = consegna;
        dati.append(elemento('dt', 'Destinatario'), elemento('dd', destinatario),
            elemento('dt', 'Indirizzo'), elemento('dd', indirizzo + ' ' + numeroCivico),
            elemento('dt', 'Località'), elemento('dd', cap + ' ' + comune + ' (' + provincia + ')'),
            elemento('dt', 'Telefono'), elemento('dd', telefono));
        form.hidden = true;
        riepilogo.hidden = false;
        document.querySelector('#titolo-verifica').focus();
    });
};

modifica.onclick = () => {
    riepilogo.hidden = true;
    form.hidden = false;
    form.elements.destinatario.focus();
};

conferma.onclick = () => esegui(async () => {
    conferma.disabled = true;
    modifica.disabled = true;
    try {
        const ordine = await api('checkout', 'POST', consegna);
        ordineInviato = true;
        riepilogo.hidden = boxOrdine.hidden = true;
        stato.textContent = ordine.messaggio + ' Numero ordine ' + ordine.idOrdine + '.';
        const link = elemento('a', 'Visualizza ordine');
        link.href = 'ordini.html?id=' + encodeURIComponent(ordine.idOrdine);
        stato.append(' ', link);
        document.querySelector('h1').textContent = 'Conferma ordine';
        link.focus();
    } catch (errore) {
        riepilogo.hidden = true;
        stato.textContent = errore.message + ' Verifica lo storico ordini e il carrello.';
        accesso.hidden = errore.status !== 401;
        form.hidden = errore.status !== 400;
        boxOrdine.hidden = form.hidden;
    } finally {
        conferma.disabled = modifica.disabled = false;
    }
});
