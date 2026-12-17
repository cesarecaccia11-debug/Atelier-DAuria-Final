import { leggiCsrf } from "/js/sessione.js";

const statusMessage = document.querySelector('#stato-admin');
const productList = document.querySelector('#lista-admin');
const form = document.querySelector('#prodotto-form');
const typeField = form.elements.tipo;
const formTitle = document.querySelector('#titolo-form');
const deactivateButton = document.querySelector('#disattiva-prodotto');
const dressFields = document.querySelector('#dati-abito');
const accessoryFields = document.querySelector('#dati-accessorio');
const sizeFields = document.querySelector('#quantita-taglie');
const dressSizes = ['XS', 'S', 'M', 'L', 'XL', 'XXL'];
let selectedId = null;

function renderSizeFields(values = {}) {
  const sizes = typeField.value === 'ABITO' ? dressSizes : ['UNICA'];
  sizeFields.replaceChildren(...sizes.map((size) => {
    const label = document.createElement('label');
    label.textContent = size;
    const input = document.createElement('input');
    input.type = 'number'; input.name = `taglia-${size}`; input.min = '0'; input.step = '1'; input.required = true;
    input.value = values[size] ?? '';
    input.setAttribute('aria-label', `Quantità per taglia ${size}`);
    label.append(input);
    return label;
  }));
  dressFields.hidden = typeField.value !== 'ABITO';
  accessoryFields.hidden = !dressFields.hidden;
  form.elements.tipoAccessorio.disabled = accessoryFields.hidden;
  form.elements.tipoAccessorio.required = !accessoryFields.hidden;
}

function resetForm() {
  selectedId = null;
  form.reset();
  typeField.value = 'ABITO';
  formTitle.textContent = 'Inserisci prodotto';
  deactivateButton.hidden = true;
  renderSizeFields();
  productList.querySelectorAll('button').forEach((button) => button.classList.remove('selected'));
}

async function request(url, options = {}) {
  const headers = { Accept: 'application/json', ...options.headers };
  if (options.method && options.method !== 'GET') {
    headers['X-XSRF-TOKEN'] = await leggiCsrf();
  }
  if (options.body && !(options.body instanceof FormData)) {
    headers['Content-Type'] = 'application/json';
  }
  const response = await fetch(url, {
    ...options,
    headers
  });
  if (!response.ok) {
    let message = response.status === 401 ? 'Accedi come amministratore per gestire il catalogo.'
      : response.status === 403 ? 'Il tuo account non ha i privilegi di amministratore.'
      : 'Operazione non riuscita.';
    try { message = (await response.json()).messaggio || message; } catch { /* risposta senza JSON */ }
    throw new Error(message);
  }
  return response.status === 204 ? null : response.json();
}

async function loadProducts() {
  try {
    const products = await request('/api/admin/catalogo');
    if (!products.length) {
      const empty = document.createElement('li'); empty.className = 'muted'; empty.textContent = 'Nessun prodotto presente.';
      productList.replaceChildren(empty); return;
    }
    productList.replaceChildren(...products.map((product) => {
      const item = document.createElement('li');
      const button = document.createElement('button'); button.type = 'button';
      button.className = `admin-product${product.attivo ? '' : ' inactive'}`;
      button.setAttribute('aria-label', `Modifica ${product.nome}${product.attivo ? '' : ', disattivato'}`);
      const name = document.createElement('span'); name.textContent = product.nome;
      const type = document.createElement('small'); type.textContent = `${product.tipo === 'ABITO' ? 'Abito' : 'Accessorio'}${product.attivo ? '' : ' · Disattivato'}`;
      button.append(name, type); button.addEventListener('click', () => selectProduct(product, button));
      item.append(button); return item;
    }));
  } catch (error) {
    statusMessage.textContent = error.message;
    productList.replaceChildren();
  }
}

async function selectProduct(product, button) {
  try {
    const fullProduct = await request(`/api/admin/catalogo/${encodeURIComponent(product.idProdotto)}`);
    selectedId = product.idProdotto;
    productList.querySelectorAll('button').forEach((item) => item.classList.remove('selected'));
    button.classList.add('selected');
    const values = Object.fromEntries((fullProduct.varianti || []).map((variant) => [variant.taglia, variant.quantitaDisponibile]));
    form.elements.tipo.value = product.tipo;
    form.elements.nome.value = product.nome;
    form.elements.prezzo.value = product.prezzo;
    form.elements.colore.value = product.colore || '';
    form.elements.materiale.value = product.materiale || '';
    form.elements.immagine.value = product.immagine || '';
    form.elements.descrizione.value = product.descrizione || '';
    form.elements.designer.value = product.designer || '';
    form.elements.stile.value = product.stile || '';
    form.elements.tipoAccessorio.value = fullProduct.tipoAccessorio || '';
    renderSizeFields(values);
    formTitle.textContent = 'Modifica prodotto';
    deactivateButton.hidden = !product.attivo;
    statusMessage.textContent = `Stai modificando “${product.nome}”.`;
  } catch (error) {
    statusMessage.textContent = error.message;
  }
}

function buildPayload(immagineCaricata = null) {
  const data = new FormData(form);
  const sizes = typeField.value === 'ABITO' ? dressSizes : ['UNICA'];
  return {
    tipo: data.get('tipo'), nome: data.get('nome'), prezzo: data.get('prezzo') === '' ? null : data.get('prezzo'),
    colore: data.get('colore') || null, materiale: data.get('materiale') || null,
    immagine: immagineCaricata || data.get('immagine')?.trim() || null, descrizione: data.get('descrizione') || null,
    designer: data.get('designer') || null, stile: data.get('stile') || null,
    tipoAccessorio: data.get('tipoAccessorio')?.trim() || null,
    varianti: sizes.map((size) => ({ taglia: size, quantitaDisponibile: data.get(`taglia-${size}`) === '' ? null : Number(data.get(`taglia-${size}`)) }))
  };
}

typeField.addEventListener('change', () => renderSizeFields());
document.querySelector('#nuovo-prodotto').addEventListener('click', resetForm);
form.addEventListener('submit', async (event) => {
  event.preventDefault();
  statusMessage.textContent = 'Salvataggio in corso…';
  const editing = selectedId !== null;
  try {
    let immagineCaricata = null;
    const file = form.elements.immagineFile.files[0];
    if (file) {
      const immagineForm = new FormData();
      immagineForm.append('file', file);
      const upload = await request('/api/admin/catalogo/immagine', { method: 'POST', body: immagineForm });
      immagineCaricata = upload.immagine;
    }
    await request(editing ? `/api/admin/catalogo/${encodeURIComponent(selectedId)}` : '/api/admin/catalogo', {
      method: editing ? 'PUT' : 'POST', body: JSON.stringify(buildPayload(immagineCaricata))
    });
    statusMessage.textContent = editing ? 'Prodotto aggiornato correttamente.' : 'Prodotto inserito correttamente.';
    resetForm(); await loadProducts();
  } catch (error) { statusMessage.textContent = error.message; }
});
deactivateButton.addEventListener('click', async () => {
  if (selectedId === null || !window.confirm('Disattivare questo prodotto dal catalogo?')) return;
  try {
    await request(`/api/admin/catalogo/${encodeURIComponent(selectedId)}`, { method: 'DELETE' });
    statusMessage.textContent = 'Prodotto disattivato. La scheda è stata conservata per gli ordini storici.';
    resetForm(); await loadProducts();
  } catch (error) { statusMessage.textContent = error.message; }
});
renderSizeFields();
loadProducts();
