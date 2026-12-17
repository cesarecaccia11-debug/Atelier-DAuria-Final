const list = document.querySelector('#lista-prodotti');
const statusMessage = document.querySelector('#stato-catalogo');

function safeImage(reference) {
  if (!reference) return null;
  try {
    const url = new URL(reference, window.location.origin);
    return ['http:', 'https:'].includes(url.protocol) ? url.href : null;
  } catch {
    return null;
  }
}

function renderProduct(product) {
  const card = document.createElement('article');
  card.className = 'product-card';
  const image = document.createElement('div');
  image.className = 'product-image';
  image.setAttribute('aria-hidden', 'true');
  const imageUrl = safeImage(product.immagine);
  if (imageUrl) {
    image.style.backgroundImage = `linear-gradient(180deg, transparent 70%, rgba(32, 27, 24, .12)), url("${imageUrl.replaceAll('"', '%22')}")`;
    image.classList.add('has-image');
  } else {
    image.textContent = product.tipo === 'ABITO' ? 'A' : '✳';
  }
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
  bottom.append(price, link);
  content.append(type, name, details, bottom);
  card.append(image, content);
  return card;
}

async function loadCatalog(query = '') {
  statusMessage.textContent = 'Caricamento della collezione…';
  list.replaceChildren();
  try {
    const response = await fetch(`/api/catalogo?q=${encodeURIComponent(query)}`, { headers: { Accept: 'application/json' } });
    if (!response.ok) throw new Error('Non è stato possibile caricare il catalogo. Riprova tra poco.');
    const products = await response.json();
    if (products.length === 0) {
      statusMessage.textContent = query ? 'Nessun prodotto corrisponde alla ricerca.' : 'La collezione non contiene ancora prodotti.';
      return;
    }
    statusMessage.textContent = `${products.length} ${products.length === 1 ? 'prodotto' : 'prodotti'} in collezione`;
    list.replaceChildren(...products.map(renderProduct));
  } catch (error) {
    statusMessage.textContent = error.message;
  }
}

document.querySelector('#ricerca-form').addEventListener('submit', (event) => {
  event.preventDefault();
  loadCatalog(new FormData(event.currentTarget).get('q').trim());
});

loadCatalog();
