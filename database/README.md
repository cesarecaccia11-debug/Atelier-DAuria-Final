# Database di Atelier d’Auria

Lo schema usa T-SQL per Microsoft Azure SQL Database. I quattro moduli accedono alla persistenza tramite i propri DAO Spring JDBC, sotto i rispettivi Service. Gli script sono separati dall’avvio di Spring Boot.

## File e installazione iniziale

Una versione precedente è stata installata tramite l’editor di query Azure nel database di sviluppo `AtelierDAuriaDev`. Usare le verifiche in sola lettura per determinare quale versione è effettivamente installata prima del deploy.

| File | Scopo |
|---|---|
| [01_schema.sql](01_schema.sql) | Script originale con batch `GO`. Crea le 11 tabelle, i vincoli, gli indici, la vista e i trigger. |
| [02_inoltro_ordine.sql](02_inoltro_ordine.sql) | Script originale con batch `GO`. Crea la procedura di checkout. |
| [03_migrazione_catalogo.sql](03_migrazione_catalogo.sql) | Converte in transazione lo schema precedente, anche con righe esistenti. Per impostazione iniziale verifica la DDL e annulla la transazione. |
| [azure-editor/01_schema_per_editor_azure.sql](azure-editor/01_schema_per_editor_azure.sql) | Copia usata nell’editor Azure. Crea gli stessi oggetti, evita `GO`, verifica il nome del database e interrompe l’installazione se trova tabelle in `dbo`. Esegue il rollback esplicito in caso di errore e mostra i conteggi finali. |
| [azure-editor/02_inoltro_ordine_per_editor_azure.sql](azure-editor/02_inoltro_ordine_per_editor_azure.sql) | Copia usata nell’editor Azure. Crea la stessa procedura, evita `GO` e verifica il nome del database, la presenza delle tabelle d’ordine e l’assenza della procedura. Mostra l’ID dell’oggetto creato. |

Per una **nuova installazione su un database vuoto**, scegliere una sola coppia ed eseguire prima `01`, poi `02`. Le copie dell’editor inviano i singoli `CREATE` di vista, trigger e procedura tramite `sys.sp_executesql`. I corpi degli oggetti, le definizioni delle tabelle e i vincoli coincidono con gli originali. Le differenze riguardano il controllo della destinazione, la gestione degli errori di installazione e i risultati diagnostici.

Gli originali sono destinati a un client che riconosce `GO`. Su un’istanza locale SQL Server 2019 o successiva, con un database di test già creato e vuoto, l’esempio usa `sqlcmd` (ODBC) dalla radice della repository. Le colonne `VARCHAR` del Catalogo usano collation UTF-8 esplicite e i limiti sono in byte. [Collation e supporto Unicode](https://learn.microsoft.com/en-us/sql/relational-databases/collations/collation-and-unicode-support)

```powershell
sqlcmd -S localhost -d AtelierDAuriaTest -E -b -f 65001 -i database/01_schema.sql
if ($LASTEXITCODE -eq 0) {
    sqlcmd -S localhost -d AtelierDAuriaTest -E -b -f 65001 -i database/02_inoltro_ordine.sql
}
```

`01_schema.sql` mantiene una sola transazione attraverso più batch sulla stessa connessione. Entrambe le coppie sono a esecuzione singola. Verificare sempre server e database selezionati prima di lanciare DDL. Se una nuova installazione si interrompe al secondo script, controllare quali oggetti esistono prima di riprendere dal solo `02`.

## Migrazione di un database esistente

Se anche i due clienti di prova possono essere eliminati, usare la
[reinizializzazione completa](azure-editor/REINIZIALIZZAZIONE.md) per ripartire
con tutte le tabelle vuote sul database esistente.

Per aggiornare `AtelierDAuriaDev` con due soli clienti e le altre dieci tabelle
vuote, seguire la [procedura selettiva in Query Editor](azure-editor/AGGIORNAMENTO-SELETTIVO.md).
Lo script `03_migrazione_catalogo.sql` resta disponibile per altri casi in cui
è necessario mantenere dati di Catalogo o Vendite.

1. Confrontare colonne, PK, FK, indici, vista e procedura con lo schema precedente tramite il catalogo di sistema. Verificare anche i riferimenti da applicazioni, job e SQL dinamico, che possono sfuggire al controllo automatico delle dipendenze.
2. Predisporre un punto di ripristino, provare il recupero su una copia isolata e concordare una finestra di manutenzione. Sospendere le scritture di Catalogo e Vendite prima di applicare la modifica. Il binario precedente usa le vecchie colonne e chiavi, quindi applicazione e database vanno aggiornati nella stessa finestra.
3. Nella stessa sessione SQL creare `#TipiAccessorio (IdProdotto BIGINT NOT NULL PRIMARY KEY, Tipo NVARCHAR(255) NOT NULL)` e caricarvi, con parametri, un tipo merceologico approvato per ogni accessorio esistente. Su un database privo di accessori la mappatura è vuota. Per i nomi, riferimenti immagine o altri campi oltre i nuovi limiti, concordare valori compatibili e conservare gli originali nel piano di recupero. Lo script si interrompe su valori troppo lunghi e su mappature incomplete.
4. Impostare `@DatabaseAtteso` sul nome della copia. Eseguire `03_migrazione_catalogo.sql` come batch unico con `@Conferma = 0` e verificare il rollback. Ripetere sulla copia con `@Conferma = 1` ed eseguire la suite SQL d’integrazione sullo schema aggiornato. Dopo l’approvazione ripetere sul database di destinazione con lo stesso piano.
5. Verificare conteggi, vincoli affidabili, apertura di un vecchio dettaglio prodotto, carrelli esistenti, storico e checkout concorrente. Gli ID numerici esistenti mantengono le stesse cifre come stringhe, incluse tutte le FK. I nuovi ID sono UUID testuali.

Lo script converte in loco le colonne, sostituisce vista e checkout nella stessa transazione e ripristina lo schema precedente se c’è un errore prima del commit. Dopo il commit, per tornare alla versione precedente usare il ripristino concordato su un database separato e riconciliare eventuali scritture successive prima di riattivare il servizio. I nuovi UUID non sono convertibili in `BIGINT`.

## Verifica in sola lettura

Nell’editor Azure, selezionare il database autorizzato ed eseguire queste query. Lo schema aggiornato comprende 11 tabelle, 13 FK abilitate e attendibili, `dbo.GiacenzaProdotto` e `dbo.InoltraOrdine`. L’ultima query mostra l’indice univoco filtrato che protegge le prenotazioni. Le query consultano il catalogo di sistema.

```sql
SELECT DB_NAME() AS DatabaseCorrente;

SELECT name AS Tabella
FROM sys.tables
WHERE schema_id = SCHEMA_ID(N'dbo')
ORDER BY name;

SELECT OBJECT_NAME(c.object_id) AS Tabella, c.name AS Colonna, TYPE_NAME(c.user_type_id) AS Tipo,
       c.max_length, c.is_nullable, c.is_identity, c.collation_name
FROM sys.columns AS c
WHERE c.object_id IN (OBJECT_ID(N'dbo.Prodotto'), OBJECT_ID(N'dbo.Abito'), OBJECT_ID(N'dbo.Accessorio'),
    OBJECT_ID(N'dbo.VarianteProdotto'), OBJECT_ID(N'dbo.RigaCarrello'), OBJECT_ID(N'dbo.RigaOrdine'))
ORDER BY Tabella, c.column_id;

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
| `Prodotto` | `IdProdotto VARCHAR(255)` è la PK. `Nome VARCHAR(16)` è obbligatorio. `img VARCHAR(100)` contiene il riferimento del file. Materiale, colore, descrizione e `QuantitàDisp` sono facoltativi. |
| `Abito`, `Accessorio` | `IdProdotto` è l’unica PK di ciascun sottotipo e una FK semplice a `Prodotto`. Vincoli aggiuntivi sul discriminante del prodotto preservano la coerenza dei sottotipi. Designer e stile sono obbligatori per l’abito. `Accessorio.Tipo` è il tipo merceologico obbligatorio, distinto dal discriminante `TipoProdotto`. |
| `VarianteProdotto` | `IdVariante VARCHAR(255)` è la PK e `IdProdotto VARCHAR(255)` la FK obbligatoria. C’è al massimo una variante per taglia. `Taglia` usa `NVARCHAR` e un vincolo `CHECK` coerente con l’enum Java. `QuantitàDisp` è obbligatoria e non negativa. |
| `Carrello`, `RigaCarrello` | Un cliente ha da zero a un carrello, identificato da `IdCliente`. Il carrello ha da zero a molte righe, ciascuna identificata dalla coppia cliente–variante e con quantità positiva. Il subtotale e il numero di pezzi si calcolano sulle righe e sui prezzi correnti. |
| `Ordine`, `RigaOrdine` | Un cliente ha da zero a molti ordini. Ogni ordine creato dalla procedura ha almeno una riga, un importo, un timestamp UTC, uno stato e tutti i campi di consegna. Ogni riga ha PK `(IdOrdine, NumeroRiga)`, FK obbligatoria alla variante, quantità positiva e prezzo unitario storico. |
| `Appuntamento` | Un cliente ha da zero a molti appuntamenti. Ogni appuntamento ha sede, data e ora, stato, una FK al cliente e una FK facoltativa all’amministratore. Un amministratore può seguire più appuntamenti. La nota è facoltativa. |

Gli identificativi numerici generati sono `BIGINT IDENTITY`. Prezzi e importi sono `DECIMAL(19,4)`. La nascita è `DATE`, i timestamp sono `DATETIME2(0)` e gli stati usano codici `NVARCHAR` condivisi con gli enum Java. Gli indirizzi di consegna seguono i sette campi di RAD e casi di test. Paese, valute aggiuntive e formati esteri richiedono un contratto di consegna separato.

Le FK usano `NO ACTION` per preservare i riferimenti. La disattivazione di prodotti e varianti avviene con `Prodotto.Attivo` e `VarianteProdotto.Attiva`. Il catalogo filtra gli elementi attivi e il checkout esclude entrambi i livelli disattivati. La fonte autorevole è `VarianteProdotto.QuantitàDisp`. La vista `GiacenzaProdotto` somma le varianti attive per il Catalogo. La colonna facoltativa `Prodotto.QuantitàDisp` rappresenta il campo del modello approvato e viene lasciata a `NULL` dall’applicazione. Usare la vista quando serve il totale per prodotto. Il prezzo e i dati di consegna restano quelli dell’acquisto. Nome e altri metadati continuano a provenire dal catalogo.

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
| Variante insufficiente o non vendibile | Una riga di risposta con `IdVarianteNonDisponibile` testuale e `QuantitaDisponibile`, pari a zero se disattivata. Se ce ne sono più di una, viene restituita la prima per ID. Nessuna modifica viene confermata. |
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
- **Prodotti.** Riportare gli ID testuali, le PK/FK delle specializzazioni, il tipo merceologico dell’accessorio, i limiti in byte e la fonte della giacenza per variante. Documentare taglie, attivazione, campi facoltativi e prezzo decimale.
- **Carrello e ordine.** Usare `IdCliente` come riferimento, esplicitare la FK di `RigaCarrello` alla testata, derivare subtotale e numero di pezzi e aggiungere PK composta e FK alla variante di `RigaOrdine`. Documentare prezzo storico, stato, data UTC, dati di consegna e transazione di checkout.
- **Appuntamenti.** Esplicitare l’ID numerico, le FK al cliente e all’amministratore, la sede canonica, la data e ora locale, nota e amministratore opzionali, stato iniziale e unicità delle sole prenotazioni confermate. L’agenda è una regola applicativa calcolata dagli appuntamenti e dalla configurazione.
