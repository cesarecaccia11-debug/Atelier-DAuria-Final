# Creare il primo amministratore

Il primo amministratore si crea con un comando interattivo di manutenzione
separato dall'avvio di Spring Boot. La registrazione pubblica continua a creare
clienti, mentre l'amministratore è registrato in `dbo.Amministratore` con ruolo
`AMMINISTRATORE`.

1. Dopo la [verifica dello schema ricostruito](../database/azure-editor/RICOSTRUZIONE.md),
   ottieni l'approvazione per l'inserimento su `ateliertest / AtelierDAuriaDev`.
   Usa un'identità SQL autorizzata a leggere le due tabelle utenti e inserire in
   `dbo.Amministratore`, nel contesto delle autorizzazioni già approvate. Tieni
   sospesi registrazioni e aggiornamenti email per la durata del provisioning.
2. Scegli una password per l'amministratore di almeno 16 caratteri da conservare
   nel gestore di password. In un terminale PowerShell interattivo, senza
   trascrizione, esegui dalla radice con JDK 25. I test forniscono il classpath
   con le dipendenze JDBC e Argon2 usate dall'applicazione.

   ```powershell
   .\mvnw.cmd clean test
   if ($LASTEXITCODE -ne 0) { throw 'Test Maven non riusciti.' }
   $reportArgon = 'target/surefire-reports/TEST-it.atelierdauria.utenti.service.ArgonPasswordEncoderTest.xml'
   $risultatoArgon = [xml](Get-Content -Raw -LiteralPath $reportArgon)
   $classpathAdmin = ($risultatoArgon.testsuite.properties.property |
       Where-Object name -eq 'surefire.test.class.path').value
   java --class-path $classpathAdmin .\tools\GeneraHashAmministratore.java
   ```

3. Digita `CREA PRIMO AMMINISTRATORE`. Inserisci codice fiscale, nome, cognome,
   email, password applicativa e conferma. Inserisci quindi utente e password
   della connessione Azure SQL. Gli input sensibili sono letti senza eco.
   Il comando verifica TLS, destinazione e schema, usa l'encoder Argon2id comune
   e passa l'hash direttamente al DAO con SQL parametrizzato e una transazione.
   La password applicativa e l'hash non compaiono nell'output.
4. Verifica l'esito prima di riprovare, soprattutto dopo una disconnessione.
   Il comando consente solo il primo amministratore e rifiuta l'email già
   assegnata a un cliente. I vincoli e i trigger del database restano attivi.
5. Accedi con il nuovo amministratore da `/account.html` su HTTPS.
   `GET /api/utenti/me` deve restituire 200 con ruolo `AMMINISTRATORE`.
   Verifica che la homepage mostri l'area amministrativa e che Catalogo,
   Agenda e Ordini ricevuti siano consultabili. Dopo il logout verifica
   il 401 sulle relative API. Un cliente autenticato deve ricevere 403
   e non vedere il collegamento amministrativo.
