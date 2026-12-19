# Aggiornamento selettivo di Catalogo e Vendite

Usare [06_aggiornamento_selettivo_catalogo.sql](06_aggiornamento_selettivo_catalogo.sql)
per `ateliertest.database.windows.net / AtelierDAuriaDev` se lo schema è ancora
quello BIGINT, ci sono due clienti e tutte le altre dieci tabelle sono vuote.

| Oggetto | Intervento |
|---|---|
| `Prodotto`, `VarianteProdotto` | Ricreazione con PK testuali senza `IDENTITY`, FK prodotto–variante, unicità di prodotto/taglia e controlli sulla giacenza. |
| `Abito`, `Accessorio` | Ricreazione con PK testuali, FK semplice e vincolo composto sul discriminante. `Accessorio.Tipo` è il tipo merceologico obbligatorio. |
| `RigaCarrello`, `RigaOrdine` | Ricreazione per il riferimento testuale alla variante. Ripristino delle PK, delle FK verso le testate e degli indici sulle varianti. |
| `Carrello`, `Ordine` | Testate mantenute in luogo. Le FK dalle nuove righe puntano alle testate esistenti. |
| `UtenteRegistrato`, `Amministratore`, `Appuntamento` | Mantenuti in luogo con dati, progressivi, vincoli, FK, indici e trigger. Il batch legge solo il conteggio dei clienti e usa lock per stabilizzare il preflight. |
| `GiacenzaProdotto`, `InoltraOrdine` | Aggiornati con `ALTER` e con i corpi già approvati. Conservano identità e permessi degli oggetti. La vista mantiene gli stessi nomi di colonna. [ALTER VIEW](https://learn.microsoft.com/en-us/sql/t-sql/statements/alter-view-transact-sql) [ALTER PROCEDURE](https://learn.microsoft.com/en-us/sql/t-sql/statements/alter-procedure-transact-sql) |

Con le sei tabelle vuote questa procedura elimina la conversione di valori, le
colonne ponte per `IDENTITY` e la mappatura degli accessori richieste dalla
[migrazione 03](../03_migrazione_catalogo.sql). La `03` conserva le tabelle e i
record di Catalogo e Vendite e resta la candidata quando quei dati devono
essere mantenuti. Se una delle sei tabelle ha permessi espliciti o metadati
aggiuntivi, rivalutare il piano con il DBA prima di scegliere una procedura.

## Prova locale con fixture

1. Usare un SQL Server locale 2019 o successivo e un database isolato
   `AtelierDAuriaTest`. Recuperare da Git le versioni di
   `database/01_schema.sql` e `database/02_inoltro_ordine.sql` al commit
   `c28b97e` ed eseguirle solo su quel database locale vuoto.
2. Inserire due clienti di prova con ID distinti e hash Argon2id sintetici.
   Lasciare vuote le altre tabelle. Annotare in locale gli `OBJECT_ID` di
   clienti, amministratori, appuntamenti, carrello e ordine, i relativi
   progressivi `IDENTITY`, le FK degli appuntamenti, l'indice filtrato e i due
   trigger. Conservare una copia locale delle due fixture per il confronto.
3. In una copia temporanea del batch fuori da Git, sostituire solo la guardia
   iniziale di destinazione con una verifica del server locale, del database
   `AtelierDAuriaTest` e dell'assenza del motore Azure SQL Database
   (`SERVERPROPERTY('EngineEdition') <> 5`). Lasciare invariato il file per
   Azure. Nella copia locale usare la frase di prova riportata sotto e un
   riferimento al backup della fixture. Con commit nullo, verificare che
   il batch riporti 13 FK verificate prima del rollback e che dopo
   l'esecuzione siano ancora presenti le 11 FK originarie e gli ID BIGINT.
4. Inserire una testata `Carrello` di prova. Il batch deve fermarsi sui conteggi
   prima dei drop. Ripetere su una fixture pulita con una dipendenza locale
   aggiuntiva da `Prodotto`, per esempio una vista locale. Anche in quel caso
   deve fermarsi prima dei drop.
5. Ripristinare la fixture pulita e provare il commit solo in locale. Verificare
   i sette riferimenti testuali, le 13 FK abilitate e attendibili e l'identità
   degli oggetti mantenuti. Confrontare i due record in SQL, usando confronti
   binari anche per gli hash, senza scriverli in output. Verificare login cliente,
   provisioning e login amministrativo con fixture. Eseguire i [test SQL di
   Vendite](../../docs/vendite-testing.md#esecuzione-e-copertura), compreso il
   checkout concorrente per l'ultima unità. Il comando di provisioning esistente
   è vincolato alla destinazione Azure. Per la prova locale usare
   `ProvisioningAmministratore` con il DAO e la connessione locale del collaudo.

## Preflight, prova e commit su Azure

1. Richiedere l'approvazione per la finestra, sospendere tutte le scritture e
   rieseguire [00_preflight](00_preflight_ricostruzione.sql). Confrontare forme
   delle colonne, chiavi, definizioni dei vincoli e degli indici con il DDL
   sorgente. Controllare anche sinonimi, SQL dinamico, job e client esterni
   che potrebbero non comparire nelle dipendenze del catalogo.
2. Preparare un recupero indipendente secondo i punti 1 e 2 della
   [procedura di recupero](RICOSTRUZIONE.md#2-recupero-verificato-e-conservazione-dei-clienti).
   Registrare il punto di ripristino Azure e verificare una copia logica
   completa con una prova di import su SQL Server isolato. Conservare
   il backup e i relativi metadati fuori da Git. Il riferimento nel batch è
   un'attestazione operativa e non prova l'esistenza del backup.
3. In una sessione Query Editor dedicata, con approvazione per il DDL,
   impostare `@ConfermaProva = N'PROVA CATALOGO AtelierDAuriaDev'` e
   compilare `@RiferimentoRecupero` con il riferimento riservato privo di segreti.
   Con `@ConfermaCommit = NULL` il batch conclude con rollback. La prova
   acquisisce lock ed esegue DDL transazionale, quindi richiede la finestra
   anche quando si annulla. Se l'editor si disconnette, verificare da una
   nuova sessione che lock, schema e conteggi siano nello stato atteso.
4. Dopo la prova, il commit richiede approvazione esplicita e
   `@ConfermaCommit = N'COMMIT CATALOGO AtelierDAuriaDev'`. Il batch verifica
   di nuovo conteggi e dipendenze sotto lock. Prima del commit controlla
   identità degli oggetti preservati, colonne testuali e tutte le 13 FK.
5. Eseguire [05_verifica_ricostruzione.sql](05_verifica_ricostruzione.sql) subito
   dopo il commit, prima del provisioning e della riapertura delle scritture.
   Verificare accesso dei due clienti e visibilità amministrativa con la
   [procedura di provisioning](../../docs/provisioning-amministratore.md).
   Il comando usa la tabella amministratori mantenuta in luogo e verifica
   le colonne testuali e la presenza di `InoltraOrdine`.

In caso di errore prima del commit mantenere la manutenzione e verificare
lo stato dopo il rollback. Dopo il commit usare il piano di recupero verificato,
riconciliando eventuali scritture successive. Un ripristino point-in-time Azure
richiede un'approvazione separata perché crea un database di recupero.
