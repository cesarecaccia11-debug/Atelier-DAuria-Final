import {api,elemento,esegui,soldi} from './api.js';
const params=new URLSearchParams(location.search);
const admin=params.has('admin');
const percorso=(admin?'admin/':'')+'ordini';
const id=params.get('id');
const elenco=document.querySelector('#ordini');
const titolo=document.querySelector('h1');
const data=valore=>new Date(valore).toLocaleString('it-IT');
function riepilogo(o) {
    const nodo=document.createElement('article');
    nodo.append(elemento('strong','Ordine '+o.idOrdine),elemento('span',data(o.dataOrdine)),
        elemento('span',soldi(o.importo)),elemento('span',o.stato.replaceAll('_',' ')));
    if (admin) nodo.append(elemento('span',o.cliente));
    return nodo;
}
esegui(async()=>{
    if (id) {
        titolo.textContent='Dettaglio ordine';
        const d=await api(percorso+'/'+encodeURIComponent(id));
        elenco.append(riepilogo(d.ordine),elemento('h2','Articoli acquistati'));
        for (const r of d.righe) elenco.append(elemento('p',r.quantita+' × '+r.prodotto+' · '+r.taglia+' · '+soldi(r.prezzoAcquisto)+' cad.'));
        const c=d.consegna;
        elenco.append(elemento('h2','Consegna'),elemento('p',c.destinatario),
            elemento('p',c.indirizzo+' '+c.numeroCivico+', '+c.cap+' '+c.comune+' ('+c.provincia+')'),elemento('p',c.telefono));
        const torna=elemento('a','Torna agli ordini');
        torna.href='ordini.html'+(admin?'?admin':'');
        elenco.append(torna);
    } else {
        titolo.textContent=admin?'Ordini ricevuti':'I miei ordini';
        const ordini=await api(percorso);
        for (const o of ordini) {
            const nodo=riepilogo(o);
            const link=elemento('a','Dettaglio');
            link.href='ordini.html?'+(admin?'admin&':'')+'id='+encodeURIComponent(o.idOrdine);
            nodo.append(link);elenco.append(nodo);
        }
        if (!ordini.length) elenco.append(elemento('p','Nessun ordine registrato.'));
    }
});
