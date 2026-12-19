# Dimostrazione di Atelier d’Auria

## Preparazione

1. Verifica che il database di sviluppo abbia lo schema definitivo. Apri nella
   sessione di Azure SQL Query Editor il file
   [09_popolamento_demo.sql](../database/azure-editor/09_popolamento_demo.sql).
   Esegui il batch intero con `@ConfermaCommit = 0` per provare gli inserimenti
   e annullarli. Dopo il controllo, esegui il batch con `@ConfermaCommit = 1`.
   Il risultato atteso è quattro prodotti e quattordici varianti. Le esecuzioni
   successive con gli stessi prodotti lasciano prezzi e giacenze correnti.
2. Usa la [procedura di provisioning](provisioning-amministratore.md). Dopo la
   preparazione del classpath con Maven, avvia
   `java --class-path $classpathAdmin .\tools\GeneraHashAmministratore.java`.
   Digita `CREA PRIMO AMMINISTRATORE`, poi inserisci codice fiscale, nome,
   cognome, email, password applicativa e conferma, utente e password SQL nei
   prompt protetti. Usa le credenziali autorizzate già disponibili all'operatore.
   Il comando salva l'hash Argon2id e il ruolo `AMMINISTRATORE`.
3. Configura JDK 25 e le variabili JDBC secondo il [README](../README.md).
   Per avviare la demo in PowerShell su HTTP locale:

   ```powershell
   $env:SPRING_PROFILES_ACTIVE = 'demo'
   $env:SESSION_COOKIE_SECURE = 'false'
   .\mvnw.cmd spring-boot:run
   ```

   Il profilo `demo` apre una sola sede, Atelier d’Auria, dal lunedì al sabato
   dalle 10:00 alle 13:00 (Europe/Rome). Le sei fasce giornaliere di 30 minuti
   derivano dal calendario e dalle prenotazioni confermate. Se il database ha
   già prenotazioni per la sede, usa in configurazione lo stesso nome salvato nel DB.

## Controlli nel browser

| Modulo | Prova |
|---|---|
| Utenti | Registra un cliente di prova. Verifica l'avviso sulle password diverse, i cinque requisiti, il pulsante a occhio anche da tastiera e il rifiuto di un'email duplicata. Dopo la registrazione apri il profilo senza effettuare un secondo accesso, modifica un dato, esci e accedi di nuovo. |
| Catalogo | Controlla foto, ricerca, filtri Abiti/Accessori, dettaglio e disponibilità. Un visitatore e un cliente non devono poter accedere all'area amministrativa. Con l'amministratore, verifica la creazione o modifica di un prodotto di prova e il caricamento immagine. |
| Vendite | Apri il carrello da ospite, poi con un cliente senza articoli. Aggiungi un capo da una scheda con taglia e quantità, aggiorna e rimuovi una riga, reinseriscila e completa il checkout. Verifica ordine e storico, il decremento della disponibilità e il rifiuto di quantità superiori alla giacenza. |
| Appuntamenti | Apri due sessioni distinte con due clienti. Nel primo scegli una data futura dal lunedì al sabato e prenota. Nel secondo seleziona la stessa data dopo avere caricato la pagina e verifica la dicitura Occupata e l'impossibilità di selezionarla. Annulla con il primo, ricarica e seleziona la data con il secondo, poi verifica che la fascia sia prenotabile. Con l'amministratore consulta l'agenda e prova a spostare un appuntamento di prova. |
| Layout | Ridimensiona da desktop a smartphone. Controlla che il marchio riporti alla home, il checkout disponga i campi in verticale e il riepilogo affianchi il modulo su desktop e scenda sotto su mobile. |

Se la registrazione fallisce sul sito configurato per Azure, annota data e ora
con fuso, metodo, percorso e status di `POST /api/utenti/registrazione`, il
JSON d'errore depurato e lo status di `GET /api/utenti/csrf`. Se ricevi 201 ma
perdi l'accesso, annota lo status del successivo `GET /api/utenti/me` e verifica
nel browser la presenza di `JSESSIONID` e l'attributo `Secure`. Raccogli dal
log Spring Boot la riga `Persistenza Utenti` con `SQLState` e codice SQL, se
presente, e l'eventuale errore di rete o JavaScript in Console. Evita di
condividere il payload, le password, gli hash, le email o i valori dei cookie.

## Immagini

Le immagini sono dimostrative e originali, generate con lo strumento integrato
ImageGen. Gli asset locali sono in
[`src/main/resources/static/images/atelier`](../src/main/resources/static/images/atelier).
I prompt descrivono un interno sartoriale con abito bordeaux, un abito da sera in
raso bordeaux, un abito in seta avorio, una pochette nera con chiusura in ottone
e un foulard in seta bordeaux su pietra chiara, tutti senza marchi né testo.
Per altre immagini usa il caricamento già disponibile nell'area amministrativa.
Le immagini caricate a runtime si conservano separatamente dal JAR e dal
repository. Vedi [archiviazione immagini](CATALOGO.md#immagini).
