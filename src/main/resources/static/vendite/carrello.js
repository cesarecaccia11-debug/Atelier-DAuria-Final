import {api,elemento,esegui,soldi} from './api.js';
const elenco=document.querySelector('#righe');
const varianti=document.querySelector('#varianti');
async function aggiorna() {
    const carrello=await api('carrello');
    elenco.replaceChildren();
    for (const riga of carrello.righe) {
        const {idVariante,prodotto,taglia,prezzo}=riga.variante;
        const articolo=document.createElement('article');
        const quantita=document.createElement('input');
        Object.assign(quantita,{type:'number',min:1,step:1,value:riga.quantita});
        quantita.setAttribute('aria-label','Quantità '+prodotto+' '+taglia);
        const salva=elemento('button','Aggiorna');
        const rimuovi=elemento('button','Rimuovi');
        salva.onclick=()=>esegui(async()=>{
            if (!quantita.reportValidity()) return;
            await api('carrello/'+encodeURIComponent(idVariante)+'?quantita='+encodeURIComponent(quantita.value),'PUT');
            await aggiorna();
        });
        rimuovi.onclick=()=>esegui(async()=>{await api('carrello/'+encodeURIComponent(idVariante),'DELETE');await aggiorna();});
        articolo.append(elemento('strong',prodotto+' · '+taglia),elemento('span',soldi(prezzo)+' cad.'),quantita,
            elemento('span',soldi(riga.importo)),salva,rimuovi);
        elenco.append(articolo);
    }
    if (!carrello.righe.length) elenco.append(elemento('p','Il carrello è vuoto.'));
    document.querySelector('#totale').textContent='Subtotale '+soldi(carrello.subtotale);
}
document.querySelector('#aggiunta').onsubmit=event=>{
    event.preventDefault();
    esegui(async()=>{
        await api('carrello/'+encodeURIComponent(varianti.value)+'?quantita='+document.querySelector('#quantita').value,'POST');
        await aggiorna();
    });
};
esegui(async()=>{
    await aggiorna();
    for (const v of await api('varianti')) varianti.add(new Option(v.prodotto+' · '+v.taglia+' · '+soldi(v.prezzo),v.idVariante));
});
