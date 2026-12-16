# Database di Atelier d’Auria

Lo schema usa T-SQL per Microsoft Azure SQL Database. I quattro moduli accedono alla persistenza tramite i propri DAO Spring JDBC, sotto i rispettivi Service. Gli script sono separati dall’avvio di Spring Boot.

## File e installazione iniziale

L’installazione iniziale sul server `ateliertest.database.windows.net`, nel database di sviluppo `AtelierDAuriaDev`, è già stata completata tramite l’editor di query Azure. Per controllare l’installazione eseguire esclusivamente le query di verifica riportate sotto.

| File | Scopo |
|---|---|
| [01_schema.sql](01_schema.sql) | Script originale con batch `GO`. Crea le 11 tabelle, i vincoli, gli indici, la vista e i trigger. |
| [02_inoltro_ordine.sql](02_inoltro_ordine.sql) | Script originale con batch `GO`. Crea la procedura di checkout. |
| [azure-editor/01_schema_per_editor_azure.sql](azure-editor/01_schema_per_editor_azure.sql) | Copia usata nell’editor Azure. Crea gli stessi oggetti, evita `GO`, verifica il nome del database e interrompe l’installazione se trova tabelle in `dbo`. Esegue il rollback esplicito in caso di errore e mostra i conteggi finali. |
| [azure-editor/02_inoltro_ordine_per_editor_azure.sql](azure-editor/02_inoltro_ordine_per_editor_azure.sql) | Copia usata nell’editor Azure. Crea la stessa procedura, evita `GO` e verifica il nome del database, la presenza delle tabelle d’ordine e l’assenza della procedura. Mostra l’ID dell’oggetto creato. |

Per una **nuova installazione su un database vuoto**, scegliere una sola coppia ed eseguire prima `01`, poi `02`. Le copie dell’editor inviano i singoli `CREATE` di vista, trigger e procedura tramite `sys.sp_executesql`. I corpi degli oggetti, le definizioni delle tabelle e i vincoli coincidono con gli originali. Le differenze riguardano il controllo della destinazione, la gestione degli errori di installazione e i risultati diagnostici.

Gli originali sono destinati a un client che riconosce `GO`. Su un’istanza locale SQL Server 2017 o successiva, con un database di test già creato e vuoto, l’esempio usa `sqlcmd` (ODBC) dalla radice della repository. [Compatibilità di TRIM](https://learn.microsoft.com/en-us/sql/t-sql/functions/trim-transact-sql)

```powershell
sqlcmd -S localhost -d AtelierDAuriaTest -E -b -f 65001 -i database/01_schema.sql
if ($LASTEXITCODE -eq 0) {
    sqlcmd -S localhost -d AtelierDAuriaTest -E -b -f 65001 -i database/02_inoltro_ordine.sql
}
```

`01_schema.sql` mantiene una sola transazione attraverso più batch sulla stessa connessione. Entrambe le coppie sono a esecuzione singola. Verificare sempre server e database selezionati prima di lanciare DDL. Se una nuova installazione si interrompe al secondo script, controllare quali oggetti esistono prima di riprendere dal solo `02`. Le revisioni future dello schema richiedono script di migrazione dedicati.

## Verifica in sola lettura

Nell’editor Azure, selezionare `AtelierDAuriaDev` ed eseguire queste query. I risultati attesi per l’installazione iniziale sono le 11 tabelle, le 11 FK abilitate e attendibili, la vista `dbo.GiacenzaProdotto` e la procedura `dbo.InoltraOrdine`. L’ultima query mostra l’indice univoco filtrato che protegge le prenotazioni. Le query consultano il catalogo di sistema e non chiamano la procedura.

```sql
SELECT DB_NAME() AS DatabaseCorrente;

SELECT name AS Tabella
FROM sys.tables
WHERE schema_id = SCHEMA_ID(N'dbo')
ORDER BY name;

SELECT name AS ChiaveEsterna,
       OBJECT_NAME(parent_object_id) AS TabellaFiglia,
       OBJECT_NAME(referenced_object_id) AS TabellaReferenziata,
       is_disabled,
       is_not_trusted
FROM sys.foreign_keys
WHERE schema_id = SCHEMA_ID(N'dbo')
ORDER BY name;

SELECT o.name, o.type_desc, m.definition
FROM sys.objects AS o
JOIN sys.sql_modules AS m ON m.object_id = o.object_id
WHERE o.object_id IN (OBJECT_ID(N'dbo.GiacenzaProdotto', N'V'),
                      OBJECT_ID(N'dbo.InoltraOrdine', N'P'));

SELECT name, is_unique, filter_definition
FROM sys.indexes
WHERE object_id = OBJECT_ID(N'dbo.Appuntamento') AND has_filter = 1;
```

## Schema e relazioni

| Tabella | Chiavi, relazioni e regole |
|---|---|
| `UtenteRegistrato` | `IdCliente` PK stabile, email univoca fino a 255, nome, cognome, hash, nascita, indirizzo, prefisso, telefono e indicatore `Attivo`. |
| `Amministratore` | `CF` PK, email univoca fino a 255, nome, cognome, hash e ruolo `AMMINISTRATORE`. |
| `Prodotto` | `IdProdotto` PK, tipo, nome, prezzo e indicatore `Attivo`. Immagine di copertina, materiale, colore e descrizione sono nullable. `Immagine` contiene un riferimento testuale al file. |
| `Abito`, `Accessorio` | `IdProdotto` è la PK di ciascun sottotipo e parte della FK a `Prodotto`. Il discriminante fisso impedisce di associare il sottotipo sbagliato o entrambi al medesimo prodotto. `Abito` ha designer e stile. Il salvataggio del catalogo inserisce anche il sottotipo coerente nella stessa transazione. |
| `VarianteProdotto` | `IdVariante` PK, `IdProdotto` FK obbligatoria. Un prodotto ha da zero a molte varianti, al massimo una per taglia. `UNICA` rappresenta la taglia unica. La quantità è obbligatoria e può essere zero. |
| `Carrello`, `RigaCarrello` | Un cliente ha da zero a un carrello, identificato da `IdCliente`. Il carrello ha da zero a molte righe, ciascuna identificata dalla coppia cliente–variante e con quantità positiva. Il subtotale e il numero di pezzi si calcolano sulle righe e sui prezzi correnti. |
| `Ordine`, `RigaOrdine` | Un cliente ha da zero a molti ordini. Ogni ordine creato dalla procedura ha almeno una riga, un importo, un timestamp UTC, uno stato e tutti i campi di consegna. Ogni riga ha PK `(IdOrdine, NumeroRiga)`, FK obbligatoria alla variante, quantità positiva e prezzo unitario storico. |
| `Appuntamento` | Un cliente ha da zero a molti appuntamenti. Ogni appuntamento ha sede, data e ora, stato, una FK al cliente e una FK facoltativa all’amministratore. Un amministratore può seguire più appuntamenti. La nota è facoltativa. |

Gli identificativi numerici generati sono `BIGINT IDENTITY`. Prezzi e importi sono `DECIMAL(19,4)`. La nascita è `DATE`, i timestamp sono `DATETIME2(0)` e gli stati usano codici `NVARCHAR` condivisi con gli enum Java. Gli indirizzi di consegna seguono i sette campi di RAD e casi di test. Paese, valute aggiuntive e formati esteri richiedono un contratto di consegna separato.

Le FK usano `NO ACTION` per preservare i riferimenti. La disattivazione di prodotti e varianti avviene con `Prodotto.Attivo` e `VarianteProdotto.Attiva`. Il catalogo filtra gli elementi attivi e il checkout esclude entrambi i livelli disattivati. La vista `GiacenzaProdotto` somma le quantità fisiche di tutte le varianti, incluse quelle disattivate. Il prezzo e i dati di consegna restano quelli dell’acquisto. Nome e altri metadati continuano a provenire dal catalogo.

## Autenticazione e ciclo di vita del cliente

`Autenticazione` offre un unico punto di accesso e restituisce un’identità interna con ruolo `CLIENTE` o `AMMINISTRATORE`. Il chiamante usa il ruolo verificato e l’identificativo stabile per autorizzare l’operazione. Le email sono confrontate senza distinzione di maiuscole e minuscole, con la stessa collation sulle due tabelle. Registrazione, modifica dell’email e creazione amministrativa devono usare la stessa validazione e rimuovere gli spazi esterni. Le due chiavi univoche e i trigger su inserimenti e aggiornamenti impediscono duplicati anche tra i ruoli. I trigger leggono la chiave dell’altra tabella con `UPDLOCK, HOLDLOCK`. Un conflitto di lock può causare un deadlock (`1205`), da gestire ripetendo l’intera operazione fallita. Un’email già assegnata restituisce un conflitto da mostrare come errore di registrazione o modifica. [Lock e concorrenza in Azure SQL](https://learn.microsoft.com/en-us/azure/azure-sql/database/analyze-prevent-deadlocks?view=azuresql)

Il futuro servizio di autenticazione dovrà generare e verificare hash Argon2id con salt casuale tramite una libreria consolidata. La colonna `PasswordHash` richiede il prefisso del formato Argon2id come controllo di base. La verifica del formato e dei parametri dell’hash spetta alla libreria. La conferma password si confronta nel flusso di registrazione.

Per una richiesta di cancellazione con ordini storici, la proposta è disattivare l’account, revocare le sessioni e conservare `IdCliente` per le FK. Il checkout rifiuta i clienti disattivati. Una volta concordata la politica di conservazione, il flusso potrà rimuovere i dati identificativi del profilo e sostituire l’email con un riferimento interno univoco. I dati identificativi e di consegna degli ordini restano personali e richiedono tempi di conservazione e accessi definiti separatamente. La disattivazione da sola conserva tutti questi dati.

## Agenda e prenotazioni

Il Service applicherà le regole dell’agenda per ricavare le fasce prenotabili per sede e sottrarrà gli appuntamenti confermati. Le regole, le eccezioni e i codici canonici delle sedi devono essere condivisi da consultazione, prenotazione e riprogrammazione. Il database confronta le sedi senza distinzione di maiuscole e minuscole e memorizza la data e ora locale dell’atelier, con secondi a zero. Il Service deve validare il fuso orario della sede e i dati dell’agenda prima della scrittura.

L’inserimento valido è subito `CONFERMATO`. L’indice univoco filtrato su `(Sede, DataOra)` respinge una seconda prenotazione attiva, anche concorrente. Il DAO dovrà tradurre il conflitto dell’indice in fascia già occupata. Un aggiornamento ad `ANNULLATO` libera la fascia al commit e conserva il record. La riprogrammazione aggiorna l’appuntamento in un’unica operazione soggetta allo stesso indice. Le sessioni di scrittura devono rispettare le opzioni `SET` per indici filtrati esplicitate nello script. Questa decisione sostituisce il passaggio «in attesa di conferma» e la conferma o il rifiuto amministrativo dello statechart RAD. [Indici filtrati in Azure SQL](https://learn.microsoft.com/en-us/sql/relational-databases/indexes/create-filtered-indexes)

## Contratto del checkout

Il DAO Vendita dovrà chiamare `dbo.InoltraOrdine` in autocommit. La procedura possiede la transazione. Il Service deve ricavare `IdCliente` dall’identità autenticata. Limitare le future scritture di checkout al permesso di eseguire la procedura per mantenere l’invariante di almeno una riga per ordine.

La procedura verifica i dati di consegna, blocca carrello e righe fino al commit, legge prezzi e giacenze sotto lock e scarta le varianti o i prodotti disattivati. Controlla la disponibilità prima di scalare lo stock e condiziona l’aggiornamento alla quantità ancora disponibile. Registra testata e righe con i valori letti per l’acquisto. Lo svuotamento delle righe diventa effettivo con lo stesso commit. Un errore ripristina anche stock e carrello. Le future operazioni che modificano un carrello devono coordinarsi con lo stesso lock sulla testata prima di intervenire sulle righe. [Hint di lock di T-SQL](https://learn.microsoft.com/en-us/sql/t-sql/queries/hints-transact-sql-table?view=azuresqldb-current)

| Esito | Risposta SQL |
|---|---|
| Ordine registrato nello stato `CREATO` | Una riga di risposta con `IdOrdine` valorizzato. |
| Variante insufficiente o non vendibile | Una riga di risposta con `IdVarianteNonDisponibile` e `QuantitaDisponibile`, pari a zero se disattivata. Se ce ne sono più di una, viene restituita la prima per ID. Nessuna modifica viene confermata. |
| Dati incompleti, cliente non attivo o carrello vuoto | Errore `51003`, `51004` o `51005` rispettivamente. `51002` indica una chiamata fuori autocommit. `51006` segnala che l’aggiornamento protetto della giacenza non ha coperto tutte le righe. |

In caso di errore SQL `1205` si può ripetere l’intera chiamata, perché la transazione vittima viene annullata. Dopo una perdita di connessione con esito del commit ignoto, verificare l’esito prima di ripetere il checkout. Gli stati successivi dell’ordine sono codificati secondo il RAD. Pagamenti, spedizioni e notifiche non fanno parte degli script.

## Riscontro sui casi di test

La seguente verifica è di coerenza con Test Plan §9 e Test Case Specification. I passaggi HTTP, i messaggi a schermo e la simulazione degli errori richiedono le implementazioni dei moduli.

| Casi | Riscontro |
|---|---|
| `TC_1.1_1–8` | Lo schema prevede dati anagrafici e recapiti obbligatori, email univoca e hash. Completezza degli input, formato email, conferma password e reindirizzamento spettano al Service e al Controller. |
| `TC_2.1_1–6` | Nome e prezzo sono obbligatori. Sono rappresentabili descrizione, colore, materiale, immagine assente o presente e una quantità per ciascuna taglia, anche zero. Il Service deve autorizzare l’amministratore e validare la completezza dell’insieme di taglie richiesto per il prodotto prima del salvataggio atomico. |
| `TC_3.1_1–6` | Il Controller e il Service applicano il requisito di autenticazione. Il checkout rifiuta carrelli vuoti e consegna incompleta, identifica una variante insufficiente e registra ordini con una o più righe aggiornando lo stock. |
| `TC_4.1_1–7` | Autenticazione e validazione delle scelte spettano al Service e al Controller. L’indice impedisce due prenotazioni attive nella stessa fascia e sede, e il cliente è obbligatorio per ogni riga. L’applicazione usa le regole dell’agenda per distinguere data indisponibile e fascia già occupata. |

Per la successiva prova su un’istanza di test, usare due connessioni con dati di prova isolati. Inviare in parallelo due checkout da carrelli distinti che chiedono l’ultima unità. Verificare che un solo ordine sia registrato, che lo stock risulti zero e che il carrello respinto sia intatto. Ripetere con due prenotazioni sulla stessa sede e fascia. Verificare un solo appuntamento attivo, poi annullarlo e verificare che una nuova prenotazione riesca.

## Aggiornamenti da riportare nel dizionario SDD §3.4

- **Utenti.** Aggiungere `IdCliente` come PK, email univoca condivisa tra i ruoli, recapiti, `PasswordHash`, stato di attivazione e `DATE` per la data di nascita. Esplicitare la PK `CF` dell’amministratore e il ruolo distinto.
- **Prodotti.** Aggiungere PK del prodotto, discriminante, PK/FK delle specializzazioni e FK della variante al prodotto. Rimuovere la coppia designer/stile dalle chiavi, l’identificativo separato dell’accessorio e la quantità memorizzata sul prodotto. Documentare taglie, attivazione, campi facoltativi e prezzo decimale.
- **Carrello e ordine.** Usare `IdCliente` come riferimento, esplicitare la FK di `RigaCarrello` alla testata, derivare subtotale e numero di pezzi e aggiungere PK composta e FK alla variante di `RigaOrdine`. Documentare prezzo storico, stato, data UTC, dati di consegna e transazione di checkout.
- **Appuntamenti.** Esplicitare l’ID numerico, le FK al cliente e all’amministratore, la sede canonica, la data e ora locale, nota e amministratore opzionali, stato iniziale e unicità delle sole prenotazioni confermate. L’agenda è una regola applicativa calcolata dagli appuntamenti e dalla configurazione.
