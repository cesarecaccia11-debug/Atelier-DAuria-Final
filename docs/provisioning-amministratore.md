# Creare il primo amministratore

La registrazione pubblica crea account in `dbo.UtenteRegistrato` con ruolo applicativo
`CLIENTE`. Il login riconosce gli amministratori da `dbo.Amministratore`, in cui lo
schema SQL ammette il ruolo `AMMINISTRATORE`. Il provisioning è un'operazione
manuale riservata al responsabile del database.

1. Ottieni l'approvazione per l'istanza Azure SQL di destinazione. Usa una connessione
   cifrata con verifica del certificato e un'identità autorizzata a leggere l'anagrafica
   e inserire in `dbo.Amministratore`. Sospendi le registrazioni e gli aggiornamenti email
   dei clienti per la durata dell'inserimento, così il controllo su entrambe le tabelle
   rimane valido anche rispetto alle richieste già in corso.
2. Scegli una password unica e casuale di almeno 16 caratteri con un gestore di password.
   Da un terminale PowerShell interattivo nella radice del progetto, genera l'hash
   Argon2id con la stessa libreria e gli stessi parametri del login. Usa il
   classpath registrato dai test Maven, disponibili dopo `.\mvnw.cmd clean test`.

   ```powershell
   $reportArgon = 'target/surefire-reports/TEST-it.atelierdauria.utenti.service.ArgonPasswordEncoderTest.xml'
   $risultatoArgon = [xml](Get-Content -Raw -LiteralPath $reportArgon)
   $classpathAdmin = ($risultatoArgon.testsuite.properties.property |
       Where-Object name -eq 'surefire.test.class.path').value
   java --class-path $classpathAdmin .\tools\GeneraHashAmministratore.java
   ```

   Il programma legge la password senza mostrarla e stampa solo l'hash. Tratta l'hash
   come materiale sensibile e trasferiscilo direttamente al client SQL tramite parametri.
   Evita di salvarlo in file, nella cronologia del terminale o in chat.
3. Esegui il seguente batch con un client SQL che supporti i parametri associati al
   comando. Associa `@CF` (nvarchar(16)), `@Email` (nvarchar(255)), `@Nome` e
   `@Cognome` (nvarchar(100)) e `@PasswordHash` (nvarchar(255)). Usa il codice fiscale,
   il nome e l'email dell'amministratore autorizzato. Il batch non modifica account esistenti.

   ```sql
   SET XACT_ABORT ON;
   BEGIN TRANSACTION;

   IF EXISTS (SELECT 1 FROM dbo.UtenteRegistrato WITH (UPDLOCK, HOLDLOCK) WHERE Email = @Email)
      OR EXISTS (SELECT 1 FROM dbo.Amministratore WITH (UPDLOCK, HOLDLOCK) WHERE Email = @Email OR CF = @CF)
       THROW 50001, N'Email o codice fiscale già utilizzati.', 1;

   INSERT INTO dbo.Amministratore (CF, Email, Nome, Cognome, PasswordHash, Ruolo)
   VALUES (@CF, @Email, @Nome, @Cognome, @PasswordHash, N'AMMINISTRATORE');

   COMMIT TRANSACTION;
   ```

4. Verifica l'accesso tramite `/account.html` su HTTPS. Dopo il ritorno alla homepage,
   `GET /api/utenti/me` deve rispondere 200 con ruolo `AMMINISTRATORE`.
   Apri l'area amministrativa e controlla che Catalogo, Agenda e Ordini ricevuti
   siano consultabili. Dopo il logout, verifica che `GET /api/utenti/me` e
   `GET /api/admin/catalogo` restituiscano 401. Verifica infine che un cliente autenticato
   riceva 403 su `GET /api/admin/catalogo`.

Non serve uno script di migrazione per lo schema condiviso nel repository.
