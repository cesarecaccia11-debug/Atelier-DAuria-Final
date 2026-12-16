# Catalogo prodotti

## Interfacce web e API

- `/` mostra ricerca e consultazione pubblica del catalogo.
- `/prodotto.html?id=<id>` mostra la scheda e la disponibilità per taglia.
- `/admin.html` offre inserimento, modifica, caricamento immagine e disattivazione.
- `GET /api/catalogo?q=...` cerca i soli prodotti attivi.
- `GET /api/catalogo/{id}` legge un prodotto attivo e le sue varianti attive.
- `GET /api/admin/catalogo` e `GET /api/admin/catalogo/{id}` richiedono un amministratore.
- `POST`, `PUT` e `DELETE /api/admin/catalogo/{id}` gestiscono i prodotti; `DELETE` disattiva prodotto e varianti.
- `POST /api/admin/catalogo/immagine` riceve un campo multipart `file` e restituisce il riferimento immagine.

Le operazioni amministrative sono protette da `CatalogoProtectionProxy`. Identità e ruolo provengono dal contratto `Autenticazione.Identita` del modulo Utenti; il proxy non accetta ruolo o identificativo da campi, query o header inviati dal browser.

## Integrazione con Gestione Utenti

Quando il login sarà disponibile, dopo aver verificato le credenziali tramite `Autenticazione.autentica`, il controller di login deve conservare l'oggetto `Autenticazione.Identita` nella sessione server con attributo `Autenticazione.Identita.class.getName()`. Al logout la sessione deve essere invalidata. `IdentitaCatalogoDaSessione` legge esclusivamente questo attributo e non crea una sessione per i visitatori.

Finché il modulo Utenti non imposta l'identità autenticata in sessione, le API di amministrazione rispondono con `401`; un'identità con ruolo `CLIENTE` riceve `403`. Non è prevista un'identità amministrativa predefinita.

## Immagini

Il database conserva in `Prodotto.Immagine` il riferimento all'immagine, non i byte del file. Il caricamento accetta PNG e JPEG validi fino a 5 MB. I file vengono salvati fuori dal repository sotto `./uploads/catalogo`; il percorso può essere sostituito con la variabile d'ambiente `CATALOGO_IMMAGINI_DIRECTORY`. L'applicazione li serve sotto `/catalogo-images/`. In distribuzione il percorso deve essere su uno storage persistente condiviso da tutte le istanze dell'applicazione.

## Persistenza e test

L'inserimento e la modifica sono transazionali e comprendono prodotto, specializzazione e varianti. La validazione richiede tutte le taglie `XS`, `S`, `M`, `L`, `XL`, `XXL` per gli abiti e `UNICA` per gli accessori; la quantità zero è valida. La disattivazione conserva i riferimenti utili agli ordini storici.

I test automatici isolano Service, Proxy e archiviazione immagini. Non si collegano al database Azure e non eseguono script SQL.
