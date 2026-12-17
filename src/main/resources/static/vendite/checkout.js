import {api,elemento,esegui,soldi,stato} from './api.js';
const form=document.querySelector('#consegna');
const riepilogo=document.querySelector('#riepilogo');
const dati=document.querySelector('#dati');
const conferma=document.querySelector('#conferma');
let consegna;
form.onsubmit=event=>{
    event.preventDefault();
    esegui(async()=>{
        const carrello=await api('carrello');
        if (!carrello.righe.length) throw Error('Il carrello è vuoto.');
        consegna=Object.fromEntries(new FormData(form));
        dati.replaceChildren();
        for (const r of carrello.righe) dati.append(elemento('p',r.quantita+' × '+r.variante.prodotto+' · '+r.variante.taglia+' · '+soldi(r.importo)));
        dati.append(elemento('strong','Subtotale '+soldi(carrello.subtotale)),
            elemento('p',Object.values(consegna).join(', ')));
        form.hidden=true;form.style.display='none';riepilogo.hidden=false;
    });
};
document.querySelector('#modifica').onclick=()=>{
    riepilogo.hidden=true;form.hidden=false;form.style.display='';
};
conferma.onclick=()=>esegui(async()=>{
    conferma.disabled=true;
    document.querySelector('#modifica').disabled=true;
    try {
        const ordine=await api('checkout','POST',consegna);
        riepilogo.hidden=true;
        stato.textContent=ordine.messaggio+' Numero ordine '+ordine.idOrdine+'.';
        document.querySelector('h1').textContent='Conferma ordine';
    } catch (errore) {
        riepilogo.hidden=true;
        stato.textContent=errore.message+' Verifica lo storico ordini e il carrello.';
    }
});
