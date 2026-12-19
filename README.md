# Atelier d'Auria

Progetto universitario Java 25 con Spring Boot, Spring JDBC e Azure SQL Database.
Lo [schema Azure SQL](database/README.md) include la base dati per i quattro sottosistemi.

## Architettura Three-Tier

Ogni modulo sotto `src/main/java/it/atelierdauria` contiene tre package.
Il `controller` riceve le richieste HTTP e delega al `service`, che applica le regole di business.
Il `dao` gestisce l'accesso ad Azure SQL con Spring JDBC.

| Modulo | Package |
| --- | --- |
| Gestione Utenti | `utenti` |
| Catalogo Prodotti | `catalogo` |
| Vendita Online | `vendita` |
| Appuntamenti | `appuntamenti` |

## Gestione Appuntamenti

La pagina `/appuntamenti/` apre il modulo. Il cliente consulta le fasce libere, prenota, vede la conferma e può annullare una propria prenotazione. L’amministratore vede tutte le prenotazioni e può modificare data e orario di una prenotazione confermata nella stessa sede. La UI usa HTML5, CSS e JavaScript serviti da Spring MVC. Il packaging JAR esistente supporta questi asset statici, mentre l’uso di JSP previsto nell’SDD richiederebbe un packaging WAR. [Risorse statiche e supporto JSP in Spring Boot](https://docs.spring.io/spring-boot/4.0/reference/web/servlet.html)

Appuntamenti usa la sessione Spring Security del modulo Utenti e indirizza i visitatori a `/account.html`. L’identità restituisce `IdCliente` per il cliente e `CF` per l’amministratore. L’identità del cliente proviene dalla sessione e le query di lettura e annullamento limitano l’accesso agli appuntamenti di quel cliente. Per l’esercizio usare HTTPS e coordinare la revoca delle sessioni con il ciclo di vita degli account. [Configurazione Spring Security](https://docs.spring.io/spring-security/reference/7.0/servlet/configuration/java.html)

### Regole dell’agenda

Per la dimostrazione, avviare con il profilo `demo` (`$env:SPRING_PROFILES_ACTIVE = 'demo'` in PowerShell).
Il profilo configura la sola sede Atelier d’Auria con fasce di 30 minuti dalle 10:00 alle 13:00,
dal lunedì al sabato, nel fuso Europe/Rome. Vedi la [guida demo](docs/demo-consegna.md).

Configurare l’agenda in un file YAML esterno, per esempio tramite `SPRING_CONFIG_ADDITIONAL_LOCATION`. Indicare una sola sede per la prenotazione cliente, con nome, fuso, giorni, intervalli, durata ed eccezioni confermati dall’atelier. Il blocco seguente è un esempio. L’applicazione parte con agenda vuota se il blocco manca.

```yaml
atelier:
  appuntamenti:
    sedi:
      - nome: Sede di esempio
        fuso-orario: Europe/Rome
        durata-minuti: 30
        intervalli:
          - giorno: MONDAY
            inizio: "09:00"
            fine: "12:00"
          - giorno: MONDAY
            inizio: "14:00"
            fine: "17:00"
        chiusure:
          - "2099-01-05"
```

Il nome di sede è quello salvato in `dbo.Appuntamento.Sede`. Conservare i nomi già usati nelle prenotazioni. Gli intervalli si svolgono nello stesso giorno e generano fasce complete nel fuso della sede. Il Service esclude le fasce già iniziate e quelle ambigue nel cambio dell’ora. Consultazione, prenotazione e spostamento usano le stesse regole. Lo scenario RAD di modifica delle disponibilità si traduce in configurazione dell’agenda. La funzione amministrativa RF_GA_6 riguarda la data e l’ora di una prenotazione.

Il modulo usa la tabella e l’indice filtrato esistenti. La conferma è immediata al commit, secondo il flusso principale del RAD e il caso `TC_4.1_7`. Lo statechart RAD raffigura un’approvazione amministrativa successiva. Lo schema approvato applica invece gli stati `CONFERMATO` e `ANNULLATO`. Il registro Observer riceve gli eventi di nuova prenotazione e spostamento solo dopo commit. La conferma al cliente è mostrata dalla pagina. [Opzioni di sessione per gli indici filtrati](https://learn.microsoft.com/en-us/sql/t-sql/statements/create-index-transact-sql?view=azuresqldb-current)

### Endpoint e verifiche

Le API sotto `/appuntamenti/api` usano `application/vnd.api+json`. Le scritture richiedono il token restituito da `GET /csrf`. [Specifiche JSON:API 1.1](https://jsonapi.org/format/1.1/)

| Requisito | Endpoint |
|---|---|
| RF_GA_1 | `GET /disponibilita?data=AAAA-MM-GG` usa l’unica sede configurata. Per lo spostamento amministrativo si può indicare la sede della prenotazione. |
| RF_GA_2, RF_GA_7 | `POST /prenotazioni` con data, ora e nota facoltativa. Restituisce la prenotazione confermata o il motivo del rifiuto. |
| RF_GA_3 | `GET /prenotazioni` e `GET /prenotazioni/{id}` |
| RF_GA_4 | `PATCH /prenotazioni/{id}` con stato `ANNULLATO` |
| RF_GA_5 | `GET /agenda` e `GET /agenda/{id}` |
| RF_GA_6 | `PATCH /agenda/{id}` con data e orario modificati |

I test JUnit/Mockito coprono le partizioni di `AgendaAppuntamenti.verificaFascia` (data mancante, passata, chiusa o prenotabile, ora mancante, trascorsa, fuori griglia o valida). I test HTTP riprendono `TC_4.1_1–7`, oltre a consultazione, proprietà, ruoli, annullamento, riprogrammazione e protezione CSRF. `TC_4.1_6` simula un errore al commit e verifica l’assenza di conferma e di notifica. Se l’esito di un commit reale è ignoto dopo una disconnessione, la pagina chiede di controllare l’agenda prima di riprovare. Per verificare la concorrenza effettiva contro Azure SQL serve un ambiente di test approvato.

## Test e avvio

Imposta `JAVA_HOME` sulla directory del JDK 25. Il Maven Wrapper scarica Maven e le dipendenze necessarie al primo utilizzo.

| Operazione | Windows PowerShell | Linux e macOS |
| --- | --- | --- |
| Test Maven | `.\mvnw.cmd clean test` | `./mvnw clean test` |
| Test JavaScript (Node 24) | `node --experimental-vm-modules --test src/test/js/integrazione-ui.test.mjs` | stesso comando |
| Avvio | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` |

Il test carica il contesto Spring e verifica la configurazione di `JdbcTemplate` senza richiedere un account Azure.

Per l'avvio configura le variabili d'ambiente nella shell o nell'IDE.

| Variabile | Valore richiesto |
| --- | --- |
| `AZURE_SQL_HOST` | Nome DNS completo del server, senza protocollo né porta |
| `AZURE_SQL_DATABASE` | Nome del database |
| `AZURE_SQL_USERNAME` | Utente SQL |
| `AZURE_SQL_PASSWORD` | Password SQL |

La configurazione JDBC usa la porta 1433, la cifratura e la verifica del certificato del server.
Non salvare credenziali nel repository.

## Deployment su Render

Crea un **Web Service** con runtime **Docker** collegato alla repository. Usa la
radice del repository come contesto e `./Dockerfile` come percorso del
Dockerfile. Lascia vuoto il comando Docker personalizzato per usare
l'entrypoint dell'immagine. L'app ascolta su `0.0.0.0` e usa `PORT` se
presente, altrimenti `8080`. Puoi usare `/` come percorso di health check HTTP.

Imposta `AZURE_SQL_HOST` (solo hostname), `AZURE_SQL_DATABASE`,
`AZURE_SQL_USERNAME` e `AZURE_SQL_PASSWORD` nelle variabili del servizio Render.
Il driver usa una connessione cifrata e convalida il certificato del server.
Il cookie di sessione resta Secure per impostazione predefinita.
Per la demo degli appuntamenti, imposta anche `SPRING_PROFILES_ACTIVE=demo`.

Le foto incluse nel progetto sono servite dal JAR. Per conservare le immagini
caricate dall'admin attraverso i redeploy, configura un disco persistente e
imposta `CATALOGO_IMMAGINI_DIRECTORY` su una directory scrivibile dall'utente
`atelier` sotto il punto di montaggio.

Per verificare la compilazione dell'immagine da una macchina con Docker:

```powershell
docker build -t atelier-dauria:local .
```

## Gestione Utenti

La homepage `/` mostra il Catalogo e collega `/account.html`, dove si accede o ci si registra. Dopo l'accesso si torna alla homepage. Da «Il tuo account» i clienti possono aprire il profilo, aggiornarlo o disattivare l'account. Le API Utenti usano JSON:API 1.1 e sessioni HTTP protette da CSRF. Le password sono salvate come hash Argon2id. Per creare un'utenza amministrativa, seguire la [procedura di provisioning](docs/provisioning-amministratore.md).

Il cookie di sessione è `HttpOnly`, `SameSite=Lax` e `Secure` per impostazione predefinita. Per lo sviluppo locale su HTTP, impostare `SESSION_COOKIE_SECURE=false` nella shell; in ambienti HTTPS mantenere il valore predefinito.


