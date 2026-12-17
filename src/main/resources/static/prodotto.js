const params = new URLSearchParams(location.search);
const statusMessage = document.querySelector('#stato-prodotto');
const detail = document.querySelector('#dettaglio-prodotto');

function safeImage(reference) {
  if (!reference) return null;
  try {
    const url = new URL(reference, location.origin);
    return ['http:', 'https:'].includes(url.protocol) ? url.href : null;
  } catch { return null; }
}

function render(product) {
  const visual = document.createElement('div');
  visual.className = 'detail-image product-image';
  const image = safeImage(product.immagine);
  if (image) {
    visual.style.backgroundImage = `linear-gradient(180deg, transparent 70%, rgba(32, 27, 24, .12)), url("${image.replaceAll('"', '%22')}")`;
    visual.classList.add('has-image');
  } else visual.textContent = product.tipo === 'ABITO' ? 'A' : '✳';
  const info = document.createElement('section');
  info.className = 'detail-info';
  const type = document.createElement('p'); type.className = 'eyebrow';
  type.textContent = product.tipo === 'ABITO' ? [product.designer, product.stile].filter(Boolean).join(' · ') || 'Abito' : product.tipoAccessorio || 'Accessorio';
  const title = document.createElement('h1'); title.textContent = product.nome;
  const price = document.createElement('p'); price.className = 'detail-price';
  price.textContent = new Intl.NumberFormat('it-IT', { style: 'currency', currency: 'EUR' }).format(product.prezzo);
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
