# Regole di collaborazione

- Lavora su un branch dedicato. Evita modifiche dirette a `main`.
- Prima di ogni push esegui `./mvnw test` (PowerShell su Windows `.\mvnw.cmd test`). Se i test falliscono, correggi il problema e ripetili prima di procedere.
- Richiedi l'approvazione esplicita del proprietario prima di effettuare un push.
- Crea una Pull Request dal branch di lavoro verso `main` e riporta i test eseguiti.
- Non attivare il merge automatico. Ogni merge richiede approvazione esplicita e intervento manuale.
- Non inserire credenziali Azure nel repository, inclusi test, documentazione e file di configurazione.
- Rispetta la separazione Controller → Service → DAO in ciascun modulo. Implementa solo i requisiti concordati.
