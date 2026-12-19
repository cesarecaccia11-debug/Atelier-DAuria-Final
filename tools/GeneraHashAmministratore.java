import java.io.Console;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import it.atelierdauria.utenti.service.ProvisioningAmministratore;
import it.atelierdauria.utenti.service.SicurezzaUtentiConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** Comando interattivo separato dall'avvio di Spring Boot. */
class GeneraHashAmministratore {
    private static final String JDBC = "jdbc:sqlserver://ateliertest.database.windows.net:1433;"
            + "databaseName=AtelierDAuriaDev;encrypt=true;trustServerCertificate=false;loginTimeout=15";

    public static void main(String[] args) {
        Console console = System.console();
        if (console == null || args.length != 0) {
            System.err.println("Avvia il comando da un terminale interattivo senza argomenti.");
            System.exit(2);
            return;
        }
        System.exit(esegui(console));
    }

    private static int esegui(Console console) {
        if (!"CREA PRIMO AMMINISTRATORE".equals(console.readLine(
                "Destinazione ateliertest / AtelierDAuriaDev. Digita CREA PRIMO AMMINISTRATORE: "))) {
            console.printf("Operazione annullata.%n");
            return 2;
        }
        char[] cf = null;
        char[] nome = null;
        char[] cognome = null;
        char[] email = null;
        char[] password = null;
        char[] conferma = null;
        char[] utenteSql = null;
        char[] passwordSql = null;
        try {
            // Nascondere anche i dati anagrafici e il nome di accesso SQL dal terminale.
            cf = console.readPassword("Codice fiscale: ");
            nome = console.readPassword("Nome: ");
            cognome = console.readPassword("Cognome: ");
            email = console.readPassword("Email: ");
            password = console.readPassword("Password amministratore (almeno 16 caratteri): ");
            conferma = console.readPassword("Conferma password: ");
            utenteSql = console.readPassword("Utente SQL autorizzato: ");
            passwordSql = console.readPassword("Password dell'utente SQL: ");
            if (utenteSql == null || utenteSql.length == 0 || passwordSql == null || passwordSql.length == 0) {
                console.printf("Connessione SQL annullata.%n");
                return 2;
            }
            try (var connessione = DriverManager.getConnection(JDBC, String.valueOf(utenteSql), String.valueOf(passwordSql))) {
                azzera(utenteSql);
                azzera(passwordSql);
                var fonte = new SingleConnectionDataSource(connessione, true);
                var jdbc = new JdbcTemplate(fonte);
                verificaDestinazione(jdbc);
                var transazione = new TransactionTemplate(new DataSourceTransactionManager(fonte));
                var servizio = new ProvisioningAmministratore(new UtenteRegistratoDao(jdbc),
                        SicurezzaUtentiConfiguration.encoderArgon2(), transazione);
                boolean creato = servizio.creaPrimo(testo(cf), testo(nome), testo(cognome), testo(email),
                        password, conferma);
                console.printf(creato ? "Primo amministratore creato.%n"
                        : "Creazione rifiutata. Esiste già un amministratore o l'email è occupata.%n");
                return creato ? 0 : 1;
            }
        } catch (IllegalArgumentException ex) {
            console.printf("Dati obbligatori o conferma password non validi.%n");
            return 2;
        } catch (SQLException | RuntimeException ex) {
            console.printf("Operazione interrotta. Verifica la connessione e l'esito prima di riprovare.%n");
            return 1;
        } finally {
            azzera(cf, nome, cognome, email, password, conferma, utenteSql, passwordSql);
        }
    }

    private static void verificaDestinazione(JdbcTemplate jdbc) throws SQLException {
        Boolean valida = jdbc.queryForObject("""
                SELECT CONVERT(bit, CASE WHEN DB_NAME() COLLATE Latin1_General_100_BIN2 = N'AtelierDAuriaDev'
                  AND CONVERT(int, SERVERPROPERTY('EngineEdition')) = 5
                  AND CONVERT(sysname, SERVERPROPERTY('ServerName')) COLLATE Latin1_General_100_BIN2
                      IN (N'ateliertest', N'ateliertest.database.windows.net')
                  AND COL_LENGTH(N'dbo.Prodotto', N'IdProdotto') = 255
                  AND COL_LENGTH(N'dbo.VarianteProdotto', N'IdVariante') = 255
                  AND OBJECT_ID(N'dbo.InoltraOrdine', N'P') IS NOT NULL THEN 1 ELSE 0 END)
                """, Boolean.class);
        if (!Boolean.TRUE.equals(valida)) {
            throw new SQLException("Destinazione o schema inattesi.");
        }
    }

    private static String testo(char[] valore) {
        return valore == null ? null : String.valueOf(valore);
    }

    private static void azzera(char[]... valori) {
        for (char[] valore : valori) {
            if (valore != null) Arrays.fill(valore, '\0');
        }
    }
}
