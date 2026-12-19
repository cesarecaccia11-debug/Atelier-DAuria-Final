import { api, elemento, soldi, stato } from "./vendite/api.js";
import { immagineProdotto } from "./js/immagine-prodotto.js";

const params = new URLSearchParams(location.search);
const statusMessage = document.querySelector('#stato-prodotto');
const detail = document.querySelector('#dettaglio-prodotto');
const accesso = document.querySelector('#accesso-acquisto');

function formAcquisto(varianti) {
  const form = document.createElement('form');
  form.className = 'form-acquisto';
  const taglia = document.createElement('select');
  taglia.required = true;
  taglia.add(new Option('Seleziona una taglia', ''));
  for (const variante of varianti) {
    const option = new Option(variante.taglia, variante.idVariante);
    taglia.add(option);
  }
  const etichetta = elemento('label', 'Taglia');
  etichetta.append(taglia);
  const quantita = document.createElement('input');
  Object.assign(quantita, { type: 'number', min: 1, step: 1, value: 1, required: true });
  const etichettaQuantita = elemento('label', 'Quantità');
  etichettaQuantita.append(quantita);
  const pulsante = elemento('button', 'Aggiungi al carrello');
  pulsante.className = 'button-primary';
  pulsante.disabled = true;
  taglia.addEventListener('change', () => {
    const variante = varianti.find(voce => voce.idVariante === taglia.value);
    pulsante.disabled = !variante;
    quantita.max = variante?.quantitaDisponibile ?? '';
    if (variante && Number(quantita.value) > variante.quantitaDisponibile) quantita.value = 1;
  });
  form.addEventListener('submit', async event => {
    event.preventDefault();
    if (pulsante.disabled || !form.reportValidity()) return;
    pulsante.disabled = taglia.disabled = quantita.disabled = true;
    stato.textContent = '';
    accesso.hidden = true;
    try {
      await api(`carrello/${encodeURIComponent(taglia.value)}?quantita=${encodeURIComponent(quantita.value)}`, 'POST');
      const link = elemento('a', 'Vai al carrello');
      link.href = '/vendite/index.html';
      stato.append('Aggiunto al carrello. ', link);
    } catch (errore) {
      stato.textContent = errore.message;
      accesso.hidden = errore.status !== 401;
    } finally {
      pulsante.disabled = taglia.disabled = quantita.disabled = false;
    }
  });
  form.append(etichetta, etichettaQuantita, pulsante);
  return form;
}

function render(product) {
  const visual = immagineProdotto(product.immagine, 'detail-image product-image', product.nome, 'eager');
  const info = document.createElement('section');
  info.className = 'detail-info';
  const type = document.createElement('p'); type.className = 'eyebrow';
  type.textContent = product.tipo === 'ABITO' ? [product.designer, product.stile].filter(Boolean).join(' · ') || 'Abito' : product.tipoAccessorio || 'Accessorio';
  const title = document.createElement('h1'); title.textContent = product.nome;
  const price = document.createElement('p'); price.className = 'detail-price';
  price.textContent = soldi(product.prezzo);
  const description = document.createElement('p'); description.className = 'detail-description';
  description.textContent = product.descrizione || 'Un pezzo della selezione Atelier d’Auria.';
  const metadata = document.createElement('dl'); metadata.className = 'product-metadata';
  for (const [label, value] of [['Colore', product.colore], ['Materiale', product.materiale]]) {
    if (!value) continue;
    const term = document.createElement('dt'); term.textContent = label;
    const descriptionValue = document.createElement('dd'); descriptionValue.textContent = value;
    metadata.append(term, descriptionValue);
  }
  const sizesTitle = document.createElement('h2'); sizesTitle.className = 'sizes-title'; sizesTitle.textContent = 'Taglie e disponibilità';
  const sizes = document.createElement('ul'); sizes.className = 'size-list';
  for (const variant of product.varianti || []) {
    const item = document.createElement('li');
    const size = document.createElement('span'); size.textContent = variant.taglia;
    const quantity = document.createElement('span');
    quantity.className = 'availability';
    quantity.textContent = variant.quantitaDisponibile > 0 ? 'Disponibile' : 'Esaurito';
    item.append(size, quantity); sizes.append(item);
  }
  if (!sizes.children.length) {
    const item = document.createElement('li'); item.textContent = 'Disponibilità non indicata'; sizes.append(item);
  }
  info.append(type, title, price, description, metadata, sizesTitle, sizes);
  const disponibili = (product.varianti || []).filter(variante => variante.attiva && variante.quantitaDisponibile > 0);
  if (disponibili.length) info.append(formAcquisto(disponibili), stato, accesso);
  detail.replaceChildren(visual, info);
}

async function load() {
  const id = params.get('id');
  if (!id || !/^[A-Za-z0-9][A-Za-z0-9._~-]{0,254}$/.test(id)) { statusMessage.textContent = 'Identificativo prodotto non valido.'; return; }
  try {
    const response = await fetch(`/api/catalogo/${encodeURIComponent(id)}`, { headers: { Accept: 'application/json' } });
    if (response.status === 404) throw new Error('Il prodotto non è disponibile nel catalogo.');
    if (!response.ok) throw new Error('Non è stato possibile caricare il prodotto.');
    const product = await response.json();
    statusMessage.textContent = '';
    document.title = `${product.nome} | Atelier d'Auria`;
    render(product);
  } catch (error) { statusMessage.textContent = error.message; }
}
load();
