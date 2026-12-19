import { immagineProdotto } from "./js/immagine-prodotto.js";

const list = document.querySelector('#lista-prodotti');
const statusMessage = document.querySelector('#stato-catalogo');
const featuredSection = document.querySelector('#in-evidenza');
const featured = document.querySelector('#prodotti-evidenza');
const search = document.querySelector('#ricerca-form');
const filters = document.querySelectorAll('[data-collezione]');
let categoria = '';
let ricercaInCorso;

function renderProduct(product) {
  const card = document.createElement('article');
  card.className = 'product-card';
  const image = immagineProdotto(product.immagine, 'product-image');
  const content = document.createElement('div');
  content.className = 'product-info';
  const type = document.createElement('p');
  type.className = 'eyebrow';
  type.textContent = product.tipo === 'ABITO' ? (product.designer || 'Abito') : (product.tipoAccessorio || 'Accessorio');
  const name = document.createElement('h3');
  name.textContent = product.nome;
  const details = document.createElement('p');
  details.className = 'product-detail';
  details.textContent = [product.colore, product.materiale].filter(Boolean).join(' · ') || (product.stile || 'Collezione Atelier');
  const bottom = document.createElement('div');
  bottom.className = 'product-bottom';
  const price = document.createElement('span');
  price.className = 'price';
  price.textContent = new Intl.NumberFormat('it-IT', { style: 'currency', currency: 'EUR' }).format(product.prezzo);
  const link = document.createElement('a');
  link.className = 'text-link';
  link.href = `/prodotto.html?id=${encodeURIComponent(product.idProdotto)}`;
  link.textContent = 'Dettagli';
  link.setAttribute('aria-label', `Dettagli di ${product.nome}`);
  bottom.append(price, link);
  content.append(type, name, details, bottom);
  if (product.quantitaTotale === 0) {
    const disponibilita = document.createElement('p');
    disponibilita.className = 'availability';
    disponibilita.textContent = 'Esaurito';
    content.append(disponibilita);
  }
  card.append(image, content);
  return card;
}

async function loadCatalog(query = '') {
  ricercaInCorso?.abort();
  const ricerca = new AbortController();
  ricercaInCorso = ricerca;
  statusMessage.textContent = 'Caricamento della collezione…';
  list.replaceChildren();
  try {
    const response = await fetch(`/api/catalogo?q=${encodeURIComponent(query)}`, {
      headers: { Accept: 'application/json' }, signal: ricerca.signal
    });
    if (!response.ok) throw new Error('Non è stato possibile caricare il catalogo. Riprova tra poco.');
    const risultati = await response.json();
    if (ricerca.signal.aborted) return;
    if (!query && !categoria) {
      const selezione = risultati.filter(p => p.quantitaTotale > 0 && p.immagine).slice(0, 3);
      featured.replaceChildren(...selezione.map(renderProduct));
      featuredSection.hidden = !selezione.length;
    }
    const products = categoria ? risultati.filter(prodotto => prodotto.tipo === categoria) : risultati;
    if (products.length === 0) {
      statusMessage.textContent = query || categoria ? 'Nessun prodotto corrisponde alla selezione.' : 'La collezione non contiene ancora prodotti.';
      return;
    }
    statusMessage.textContent = `${products.length} ${products.length === 1 ? 'prodotto' : 'prodotti'} in collezione`;
    list.replaceChildren(...products.map(renderProduct));
  } catch (error) {
    if (!ricerca.signal.aborted) statusMessage.textContent = error.message;
  }
}

search.addEventListener('submit', (event) => {
  event.preventDefault();
  loadCatalog(new FormData(event.currentTarget).get('q').trim());
});
for (const filtro of filters) {
  filtro.addEventListener('click', () => {
    categoria = filtro.dataset.collezione;
    for (const voce of filters) voce.setAttribute('aria-pressed', String(voce === filtro));
    loadCatalog(search.elements.q.value.trim());
  });
}

loadCatalog();
