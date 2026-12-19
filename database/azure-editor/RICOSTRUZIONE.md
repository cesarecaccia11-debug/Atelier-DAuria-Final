# Ricostruire AtelierDAuriaDev sul database esistente

Con due clienti e tutte le altre tabelle vuote, usare la [procedura selettiva](AGGIORNAMENTO-SELETTIVO.md).
Il documento qui sotto conserva il piano di recupero e descrive la precedente
ricostruzione integrale. I passaggi DDL di quella procedura non fanno parte
dell'aggiornamento selettivo.

Destinazione prevista `ateliertest.database.windows.net`, database `AtelierDAuriaDev`.
Questa procedura è per lo schema precedente, con ID numerici nel Catalogo, due righe
in `dbo.UtenteRegistrato` e zero righe in ognuna delle altre dieci tabelle. Abito e
Accessorio conservano la PK singola e nel nuovo schema hanno anche FK semplici al
prodotto. Il tipo merceologico dell'accessorio è distinto dal discriminante. Le
chiavi di prodotto e variante e i riferimenti di Vendite diventano testuali.

## 1. Inventario e finestra di manutenzione

1. In Azure SQL Query Editor selezionare la destinazione ed eseguire
   [00_preflight_ricostruzione.sql](00_preflight_ricostruzione.sql) in sola lettura
   con un'identità autorizzata a vedere definizioni, dipendenze e conteggi.
2. Controllare che siano presenti esattamente le undici tabelle attese e compilare
   il riepilogo dei conteggi. Verificare anche la **testata `Carrello`**, che deve
   essere vuota. Fermarsi davanti a nuovi dati, colonne utente diverse, tabelle
   o dipendenze aggiuntive, trigger DDL abilitati o metadati differenti. Verificare
   anche job, integrazioni, sinonimi e SQL dinamico che il catalogo può non rilevare.
3. Tenere traccia delle autorizzazioni efficaci dell'identità JDBC. Lo script
   mantiene utenti, ruoli e permessi a livello schema/database e si arresta in
   presenza di permessi espliciti su oggetti o colonne da ricreare. In quel caso
   il DBA deve prevedere un piano che li preservi, senza rimuoverli per aggirare il controllo.
4. Dopo l'approvazione della finestra, sospendere tutte le istanze Spring Boot
   e gli altri processi che scrivono sul database. Mantenere le scritture ferme
   dal preflight finale fino alla verifica del commit. Il preflight mostra solo
   conteggi aggregati, compresi i clienti attivi. Se un cliente è inattivo,
   conservarne lo stato e chiarire il risultato atteso del suo login prima di procedere.

## 2. Recupero verificato e conservazione dei clienti

1. Nel portale controllare la disponibilità e la retention dei backup automatici
   di `AtelierDAuriaDev`. Registrare in un canale operativo riservato il punto UTC
   di ripristino da usare, successivo alla sospensione delle scritture e precedente
   al DDL. Il ripristino point-in-time Azure crea un database separato e può
   generare costi. Richiede un'approvazione distinta. [Ripristino da backup Azure](https://learn.microsoft.com/azure/azure-sql/database/recovery-using-backups)
2. Come copia logica verificabile senza risorse Azure aggiuntive, esportare **tutto**
   lo schema e tutti i dati con SqlPackage da una macchina autorizzata durante il
   blocco delle scritture. Usare un percorso locale cifrato, ad accesso limitato,
   fuori dal repository e da sincronizzazioni non autorizzate. Il BACPAC contiene
   dati e hash e il formato non li cifra. Conservare separatamente il preflight
   redatto, il valore di seed cliente riportato dal catalogo di sistema e l'inventario
   delle impostazioni Azure esterne al BACPAC. [Export e protezione degli artefatti](https://learn.microsoft.com/sql/tools/sqlpackage/sqlpackage-export)

   Esempio con Microsoft Entra interattivo, se disponibile per il responsabile
   dell'esportazione. `$directoryRecupero` è il percorso protetto già predisposto.

   ```powershell
   $copiaAtelier = Join-Path $directoryRecupero 'AtelierDAuriaDev-prima.bacpac'
   $origineAtelier = 'Server=tcp:ateliertest.database.windows.net,1433;Database=AtelierDAuriaDev;Authentication=Active Directory Interactive;Encrypt=True;TrustServerCertificate=False'
   SqlPackage /Action:Export "/SourceConnectionString:$origineAtelier" "/TargetFile:$copiaAtelier"
   if ($LASTEXITCODE -ne 0) { throw 'Esportazione non riuscita.' }
   Get-FileHash -Algorithm SHA256 -LiteralPath $copiaAtelier
   ```

3. Importare il file su un SQL Server locale isolato e compatibile con le
   collation UTF-8. Usare una destinazione locale nuova o vuota con un nome
   dedicato e autenticazione approvata. Eseguire l'import con certificato
   attendibile e verificare conteggi, colonne, vincoli e indici, vista, procedura,
   trigger, stato dei clienti e compatibilità di `IDENTITY`. La verifica
   dell'archivio deve includere una prova di import, non solo il checksum.
   Concordare col DBA come ripristinare separatamente le impostazioni esterne
   al BACPAC e il progressivo cliente se l'import non lo conserva. Trattare anche
   la copia locale come riservata. [Import SqlPackage](https://learn.microsoft.com/sql/tools/sqlpackage/sqlpackage-import)

   ```powershell
   $destinazioneLocale = 'Server=localhost;Database=AtelierDAuriaRecupero;Integrated Security=True;Encrypt=True;TrustServerCertificate=False'
   SqlPackage /Action:Import "/SourceFile:$copiaAtelier" "/TargetConnectionString:$destinazioneLocale"
   if ($LASTEXITCODE -ne 0) { throw 'Prova di recupero non riuscita.' }
   ```

4. Fermarsi se l'esportazione, il recupero o la compatibilità della tabella clienti
   non sono verificabili. Il BACPAC è una copia logica complementare. Il rollback
   della transazione e il backup nativo Azure coprono fasi diverse del recupero.

## 3. Esecuzione approvata in Query Editor

1. Provare prima il batch con **fixture sintetiche** su SQL Server locale
   isolato. In una copia temporanea fuori dal repository, adattare esclusivamente
   la guardia della destinazione per la copia locale e verificare prima di eseguirla.
   Usare il vecchio schema e due fixture con ID non consecutivi, hash Argon2id e
   un valore corrente `IDENTITY` maggiore del massimo tra i due ID. Verificare
   il rollback con `@ConfermaCommit = 0`, il risultato con `1` e il rifiuto
   quando esiste una riga inattesa (compreso un carrello vuoto). Rieseguire i test
   di integrazione sullo schema ricreato con i dati sintetici.
2. Sul database Azure serve l'approvazione esplicita sia per una prova DDL con
   rollback sia per l'esecuzione con commit. Dopo il preflight finale e la prova
   di recupero, aprire [04_ricostruzione_controllata.sql](04_ricostruzione_controllata.sql)
   in una sessione Query Editor dedicata, in autocommit. Impostare `@Conferma` a
   `N'RICOSTRUISCI AtelierDAuriaDev'` e `@RiferimentoRecupero` al riferimento
   operativo privo di segreti della verifica eseguita. Lasciare `@ConfermaCommit = 0`
   per una prova approvata con rollback. Impostarlo a `1` solo per il commit
   approvato. Inviare l'intero batch in una sola esecuzione.
3. Il batch ricontrolla i conteggi con lock sulle undici tabelle. Copia nella
   sessione i due record completi, ricrea gli oggetti partendo dal DDL approvato
   e reinserisce i clienti con `IDENTITY_INSERT`. Confronta internamente tutti i
   campi, inclusi ID, stato e hash, controlla il contatore `IDENTITY` e poi
   chiude la transazione. La risposta contiene solo l'esito e il numero di
   clienti verificati. Le password originali restano ai titolari degli account.

## 4. Verifiche e riavvio

1. Dopo il commit, prima di riattivare scritture e provisioning,
   eseguire [05_verifica_ricostruzione.sql](05_verifica_ricostruzione.sql).
   Attendere esito positivo per le undici tabelle, i conteggi, le chiavi e i
   vincoli, i due trigger, l'indice filtrato, la vista e la procedura.
2. Impostare `AZURE_SQL_HOST=ateliertest.database.windows.net` e
   `AZURE_SQL_DATABASE=AtelierDAuriaDev` nell'ambiente della configurazione
   Spring Boot. Fornire `AZURE_SQL_USERNAME` e `AZURE_SQL_PASSWORD` tramite
   la configurazione riservata già in uso. Conservare TLS con verifica del
   certificato e le opzioni JDBC configurate per l'indice filtrato.
   Caricare la configurazione esterna della sede e degli orari. Con JDK 25,
   avviare dalla radice con `.\mvnw.cmd spring-boot:run`. Usare HTTPS in
   distribuzione. Solo in locale su HTTP si può impostare `SESSION_COOKIE_SECURE=false`.
3. Verificare la connessione JDBC tramite `GET /api/catalogo`, che deve
   restituire 200 e un elenco vuoto prima del popolamento. Usare due sessioni
   indipendenti e far accedere i titolari dei due account con le loro password.
   Ognuno verifica il profilo e il proprio carrello, ordini e appuntamenti.
   Registrare soltanto l'esito per i due accessi, senza copiare profili, cookie o password.
4. Dopo approvazione separata, seguire il
   [provisioning del primo amministratore](../../docs/provisioning-amministratore.md).
   Verificare che un visitatore riceva 401 e un cliente 403 sulle API
   amministrative e che l'amministratore autenticato possa aprire l'area riservata.
5. Usare dati sintetici su SQL Server isolato per inserimento e modifica prodotto,
   varianti, aggiunta/rimozione dal carrello, checkout concorrente con un'ultima
   unità, ordine e prezzo storico, prenotazione e annullamento, e accesso negato
   da un secondo cliente ai dati del primo. Sul database condiviso limitarsi
   ai controlli concordati, senza transazioni di test che lascino ordini o appuntamenti.

## 5. Recupero in caso di errore

- **Prima del commit** — il batch annulla la transazione. In caso di timeout o
  perdita della connessione, mantenere la manutenzione e usare una nuova sessione
  per verificare schema e conteggi. Confermare che la sessione operativa non tenga
  lock pendenti prima di decidere come ripartire.
- **Dopo il commit** — tenere ferme le scritture e far valutare al DBA le copie e
  il punto di recupero approvato. Con il BACPAC già importato localmente,
  preparare e provare un ripristino logico mirato in luogo: ripristinare nell'ordine
  il DDL precedente, i due clienti con ID e hash originali, il progressivo,
  gli oggetti e i permessi. Verificare schema, conteggi e login prima della
  riapertura. Il BACPAC completo serve come sorgente verificata.
  Se fosse necessario un ripristino Azure point-in-time, richiedere prima
  l'approvazione per il database di recupero separato e per il relativo costo.
  Riconciliare qualunque scrittura avvenuta dopo il punto scelto.
