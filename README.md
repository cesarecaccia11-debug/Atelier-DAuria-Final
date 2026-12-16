# Atelier d'Auria

Progetto universitario Java 25 con Spring Boot, Spring JDBC e Azure SQL Database.
La struttura iniziale definisce i package e la configurazione. Endpoint, logica di business e schema del database restano da definire.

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

## Test e avvio

Imposta `JAVA_HOME` sulla directory del JDK 25. Il Maven Wrapper scarica Maven e le dipendenze necessarie al primo utilizzo.

| Operazione | Windows PowerShell | Linux e macOS |
| --- | --- | --- |
| Test | `.\mvnw.cmd test` | `./mvnw test` |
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

## Collaborazione GitHub

Lavora su un branch dedicato. Prima di ogni push esegui i test e attendi l'approvazione esplicita del proprietario.
Con i test superati e il push autorizzato, pubblica il branch e apri una Pull Request verso `main`.
Il merge è manuale e richiede un'approvazione esplicita separata. Non abilitare il merge automatico.
Vedi [AGENTS.md](AGENTS.md).
