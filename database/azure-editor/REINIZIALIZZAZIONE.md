# Reinizializzare AtelierDAuriaDev

Questa procedura ricrea lo schema applicativo all'interno di
`ateliertest.database.windows.net / AtelierDAuriaDev`. Al commit vengono eliminati
i due clienti di prova e tutte le undici tabelle ripartono vuote. Il database, il
server, gli utenti SQL e la configurazione delle connessioni restano in uso.

1. **Preparazione.** Ferma Spring Boot e le altre scritture. Nel Query Editor di
   `AtelierDAuriaDev`, esegui il [preflight in sola lettura](00_preflight_ricostruzione.sql).
   Verifica due righe in `UtenteRegistrato` e zero in tutte le altre dieci
   tabelle, inclusa `Carrello`. Il reset si ferma se trova dati o oggetti
   inattesi, dipendenze aggiuntive o permessi espliciti sugli oggetti da
   ricreare. In questi casi verifica il piano con il responsabile del database.
2. **Prova con rollback.** Apri [07_reinizializzazione_completa.sql](07_reinizializzazione_completa.sql)
   in una sessione dedicata. Imposta `@ConfermaProva` come nell'esempio e
   lascia `@ConfermaCommit = NULL`. Esegui il file completo in una volta,
   senza selezionarne solo una parte. Attendi «Prova riuscita» e riesegui il
   preflight per confermare che i due clienti sono ancora presenti. Anche la
   prova acquisisce lock ed esegue DDL transazionale. Se Query Editor va in
   timeout o perde la connessione, controlla lo stato da una nuova sessione
   prima di riprovare. [Limiti di Azure Query Editor](https://learn.microsoft.com/azure/azure-sql/database/query-editor)

   ```sql
   DECLARE @ConfermaProva nvarchar(80) = N'PROVA RESET AtelierDAuriaDev';
   DECLARE @ConfermaCommit nvarchar(80) = NULL;
   ```

3. **Commit separato.** Dopo la prova, mantieni sospese le scritture e conferma
   l'eliminazione definitiva dei due clienti. Nello stesso file cambia il
   valore di `@ConfermaCommit` in `N'COMMIT RESET AtelierDAuriaDev'`, quindi
   riesegui il batch completo. Il batch ripete i controlli iniziali sotto lock e
   verifica lo schema e i conteggi finali prima del commit. Dopo il commit il
   rollback della transazione non può più recuperare i clienti.
4. **Verifica e avvio.** Prima di riaprire le scritture, esegui
   [08_verifica_reinizializzazione.sql](08_verifica_reinizializzazione.sql).
   Attendi 11 righe di riepilogo, ciascuna con conteggio zero, e 13 FK
   verificate. Avvia l'applicazione con la configurazione JDBC esistente e con
   la configurazione esterna della sede per Appuntamenti. Dal ramo integrato
   verifica che `GET /api/catalogo` restituisca 200 e un elenco vuoto.
   Puoi quindi eseguire il [provisioning del primo amministratore](../../docs/provisioning-amministratore.md)
   e riaprire la registrazione dei clienti.

Il batch usa le definizioni di installazione già versionate. La verifica
controlla anche i vincoli abilitati, i due trigger email, l'indice filtrato
delle prenotazioni, la vista di giacenza e la procedura di checkout.
