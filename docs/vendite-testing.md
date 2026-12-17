# Vendite online

Le pagine partono da /vendite/index.html. Checkout e storico si aprono dalla navigazione del carrello. Il pannello amministrativo usa /vendite/ordini.html?admin. Le API sotto /api/vendite ricavano ruolo e ID dal principal Autenticazione.Identita verificato dal provider e dal filtro account attivo di feature/utenti. Quel modulo fornisce login, sessione e GET /api/utenti/csrf. Sul solo branch vendite le richieste private richiedono l'accesso. Nessun identificativo cliente viene accettato dal frontend.

La selezione delle varianti legge Prodotto e VarianteProdotto attivi mediante le FK e la Taglia condivisa. Le scritture del carrello bloccano la testata nella stessa transazione delle righe. Al checkout la procedura dbo.InoltraOrdine decide prezzi, disponibilità e commit. In caso di connessione persa il cliente deve consultare lo storico prima di inviare un altro ordine.

## Category Partition individuale

Metodo CarrelloService.imposta, requisiti RF_GVOP_3 e RF_GVOP_5. Per i casi validi il cliente è autenticato e la variante è vendibile.

| Operazione | Quantità richiesta | Riga | Risultato atteso |
| --- | --- | --- | --- |
| Aggiunta | Zero o negativa | Qualsiasi | 400 prima del DAO |
| Aggiunta | Positiva entro la giacenza | Assente | Inserimento |
| Aggiunta | Somma pari alla giacenza | Presente | Aggiornamento cumulativo |
| Aggiunta | Somma oltre la giacenza, anche oltre INT_MAX | Presente | 409, quantità precedente conservata |
| Sostituzione | Positiva entro la giacenza | Presente | Aggiornamento assoluto |
| Sostituzione | Positiva | Assente | 404 |
| Sostituzione | Oltre la giacenza | Presente | 409 |
| Aggiunta | Positiva | Variante disattivata o esaurita | 409, zero unità vendibili |

## Esecuzione e copertura

- Unit testing con CarrelloTest (RF_GVOP_3–7), CheckoutTest (RF_GVOP_8–11 e TC_3.1_1–5) e OrdiniTest (RF_GVOP_1–2 e RF_GVOP_12). Maven esegue questi test con il test del contesto.
- System testing con VenditeHttpTest su porta HTTP casuale. Copre la pagina pubblica, il rifiuto delle richieste anonime e il rifiuto delle modifiche prive della protezione del client. Il flusso interattivo con account reali richiede l'integrazione del modulo Utenti.
- Integration testing con CheckoutSqlServerIT. Richiede un SQL Server locale dedicato, schema già installato in AtelierDAuriaTest e autorizzazione alla creazione di fixture. Le credenziali arrivano dalle variabili VENDITE_TEST_USER e VENDITE_TEST_PASSWORD. Il comando PowerShell è `.\mvnw.cmd "-Dtest=CheckoutSqlServerIT" "-Dvendite.test.port=1433" test`, sostituendo la porta con quella del server locale. La suite usa due connessioni concorrenti per l'ultima unità, controlla il carrello del cliente respinto, l'ordine con più righe e il prezzo dopo una modifica del catalogo (TC_3.1_4–6). Le fixture vengono rimosse per ID. La suite ordinaria non esegue queste scritture.
