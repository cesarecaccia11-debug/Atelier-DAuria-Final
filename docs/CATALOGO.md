# Catalogo prodotti

## Interfacce web e API

- `/` mostra ricerca e consultazione pubblica del catalogo.
- `/prodotto.html?id=<id>` mostra la scheda e la disponibilità per taglia.
- `/admin.html` offre inserimento, modifica, caricamento immagine e disattivazione.
- `GET /api/catalogo?q=...` cerca i soli prodotti attivi.
- `GET /api/catalogo/{id}` legge un prodotto attivo e le sue varianti attive.
- `GET /api/admin/catalogo` e `GET /api/admin/catalogo/{id}` richiedono un amministratore.
- `POST /api/admin/catalogo` crea un prodotto. `PUT /api/admin/catalogo/{id}` lo aggiorna e `DELETE /api/admin/catalogo/{id}` disattiva prodotto e varianti.
- `POST /api/admin/catalogo/immagine` riceve un campo multipart `file` e restituisce il riferimento immagine.

Le operazioni amministrative sono protette da `CatalogoProtectionProxy`. Identità e ruolo provengono dal contratto `Autenticazione.Identita` del modulo Utenti; il proxy non accetta ruolo o identificativo da campi, query o header inviati dal browser.

## Integrazione con Gestione Utenti

Il Catalogo legge il principal dal contesto Spring Security popolato dalla sessione del modulo Utenti. Le API amministrative restituiscono `401` al visitatore e `403` al cliente autenticato.

## Immagini

Il database conserva in `Prodotto.img` il riferimento all'immagine, lungo al massimo 100 byte UTF-8. Il JSON espone il riferimento come `immagine`.

- Le foto di home e catalogo demo sono asset versionabili del progetto in `src/main/resources/static/images/atelier/`. Spring le include nel JAR e le serve sotto `/images/atelier/`. Il seed `09_popolamento_demo.sql` usa questi URL.
- Il caricamento amministrativo accetta PNG e JPEG validi fino a 5 MB. I file sono dati dell'applicazione, salvati per impostazione predefinita in `./uploads/catalogo` (escluso da Git) e serviti sotto `/catalogo-images/`. Per una distribuzione con più istanze, impostare `CATALOGO_IMMAGINI_DIRECTORY` su uno storage persistente condiviso e includere quella cartella nel backup insieme al database.

## Persistenza e test

L'inserimento e la modifica sono transazionali e comprendono prodotto, specializzazione e varianti. La validazione richiede tutte le taglie `XS`, `S`, `M`, `L`, `XL`, `XXL` per gli abiti e `UNICA` per gli accessori; la quantità zero è valida. La disattivazione conserva i riferimenti utili agli ordini storici.

`idProdotto` e `idVariante` sono stringhe JSON. L’applicazione genera UUID e accetta nei percorsi gli ID migrati e i codici ASCII di massimo 255 caratteri che iniziano con una lettera o una cifra e contengono solo lettere, cifre, punti, trattini, underscore o tilde. Il campo `tipoAccessorio` è obbligatorio quando `tipo` vale `ACCESSORIO`. La disponibilità per taglia viene dalle varianti e `quantitaTotale` dalla vista di giacenza.

I test automatici isolano Service, Proxy e archiviazione immagini. Non si collegano al database Azure e non eseguono script SQL.
