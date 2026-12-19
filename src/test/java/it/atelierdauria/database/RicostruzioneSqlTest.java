package it.atelierdauria.database;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class RicostruzioneSqlTest {
    private static final Path AZURE = Path.of("database", "azure-editor");

    @Test
    void ricostruzioneUsaIlDdlEIlCheckoutGiaVersionati() throws IOException {
        String schema = leggi("01_schema_per_editor_azure.sql");
        String installazione = leggi("02_inoltro_ordine_per_editor_azure.sql");
        String ricostruzione = leggi("04_ricostruzione_controllata.sql");
        String ddl = estrai(schema, "(?s)(CREATE TABLE dbo\\.UtenteRegistrato .*?)\\s+COMMIT TRANSACTION;");
        String checkout = estrai(installazione, "(?ms)^(EXEC sys\\.sp_executesql N'CREATE PROCEDURE .*?^END;';)");

        assertThat(ricostruzione)
                .contains("EXEC sys.sp_executesql N'" + ddl.replace("'", "''") + "';")
                .contains(checkout)
                .doesNotContainPattern("(?m)^\\s*GO\\s*$");
    }

    @Test
    void applicaGuardiePrimaDelDropEVerificaGliHashPrimaDelCommit() throws IOException {
        String ricostruzione = leggi("04_ricostruzione_controllata.sql");
        assertThat(ricostruzione).containsSubsequence(
                "DECLARE @Conferma nvarchar(80) = NULL",
                "DECLARE @ConfermaCommit bit = 0",
                "N'RICOSTRUISCI AtelierDAuriaDev'",
                "BEGIN TRANSACTION;",
                "WITH (TABLOCKX, HOLDLOCK)",
                "IF @Righe <> @RigheAttese",
                "INTO #ClientiDaRipristinare",
                "DROP TABLE dbo.UtenteRegistrato;",
                "SET IDENTITY_INSERT dbo.UtenteRegistrato ON",
                "EXCEPT",
                "FROM dbo.UtenteRegistrato)",
                "DBCC CHECKIDENT",
                "DROP TABLE #ClientiDaRipristinare;",
                "IF @ConfermaCommit = 1",
                "COMMIT TRANSACTION;",
                "ROLLBACK TRANSACTION;")
                .contains("(N'Carrello', 'U', 0)", "DATALENGTH(PasswordHash)");
    }

    @Test
    void inventarioFinaleVerificaConteggiCoerentiConIlDdl() throws IOException {
        String schema = leggi("01_schema_per_editor_azure.sql");
        String verifica = leggi("05_verifica_ricostruzione.sql");
        assertThat(verifica).contains(
                "<> " + occorrenze(schema, "(?m)^CREATE TABLE dbo\\."),
                "type = 'PK') <> " + occorrenze(schema, " PRIMARY KEY "),
                "type = 'UQ') <> " + occorrenze(schema, " UNIQUE \\("),
                "is_not_trusted = 0) <> " + occorrenze(schema, " FOREIGN KEY "),
                "is_not_trusted = 0) <> " + occorrenze(schema, " CHECK \\("),
                "SCHEMA_ID(N'dbo')) <> " + occorrenze(schema, " DEFAULT "));
    }

    @Test
    void resetCompletoUsaIlDdlApprovatoEVerificaLoSchemaVuotoPrimaDelCommit() throws IOException {
        String reset = leggi("07_reinizializzazione_completa.sql");
        String ddl = estrai(leggi("01_schema_per_editor_azure.sql"),
                "(?s)(CREATE TABLE dbo\\.UtenteRegistrato .*?)\\s+COMMIT TRANSACTION;");
        String checkout = estrai(leggi("02_inoltro_ordine_per_editor_azure.sql"),
                "(?ms)^(EXEC sys\\.sp_executesql N'CREATE PROCEDURE .*?^END;';)");
        String verifica = leggi("08_verifica_reinizializzazione.sql");
        String controlli = estrai(verifica, "(?s)(DECLARE @Tabelle TABLE .*?)\\s+SELECT DB_NAME\\(\\)");

        assertThat(reset).contains("EXEC sys.sp_executesql N'" + ddl.replace("'", "''") + "';")
                .contains(checkout)
                .contains("(N'UtenteRegistrato', 'U', 2)")
                .doesNotContain("IDENTITY_INSERT", "#ClientiDaRipristinare", "DROP DATABASE", "CREATE DATABASE")
                .doesNotContainPattern("(?m)^\\s*GO\\s*$")
                .containsSubsequence("DECLARE @ConfermaCommit nvarchar(80) = NULL",
                        "BEGIN TRANSACTION;", "IF @Righe <> @RigheAttese", "DROP TABLE dbo.UtenteRegistrato;",
                        "EXEC sys.sp_executesql N'" + controlli.replace("'", "''") + "';",
                        "IF @ConfermaCommit IS NULL", "ROLLBACK TRANSACTION;", "COMMIT TRANSACTION;");
        assertThat(occorrenze(reset, "(?m)^\\s*DROP TABLE dbo\\.")).isEqualTo(11);
        assertThat(occorrenze(verifica, "\\(N'\\w+', 0\\)")).isEqualTo(11);
    }

    @Test
    void preflightEResetNonDipendonoDallaCollationPredefinitaDelCatalogo() throws IOException {
        String preflight = leggi("00_preflight_ricostruzione.sql");
        String reset = leggi("07_reinizializzazione_completa.sql");
        String verifica = leggi("08_verifica_reinizializzazione.sql");

        assertThat(occorrenze(preflight,
                "t\\.object_id = OBJECT_ID\\(N'dbo\\.' \\+ QUOTENAME\\(a\\.Nome\\), N'U'\\)")).isEqualTo(2);
        assertThat(reset).contains("o.object_id = OBJECT_ID(N'dbo.' + QUOTENAME(a.Nome), a.Tipo)")
                .doesNotContain("o.name = a.Nome", "o.type = a.Tipo");
        assertThat(verifica).contains("c.object_id = OBJECT_ID(N'dbo.' + QUOTENAME(atteso.Tabella), N'U')",
                "c.name COLLATE Latin1_General_100_BIN2 = atteso.Colonna")
                .doesNotContain("EXCEPT");
    }

    private static String leggi(String nome) throws IOException {
        return Files.readString(AZURE.resolve(nome)).replace("\r\n", "\n");
    }

    private static String estrai(String testo, String pattern) {
        var match = Pattern.compile(pattern).matcher(testo);
        assertThat(match.find()).isTrue();
        return match.group(1).stripTrailing();
    }

    private static long occorrenze(String testo, String pattern) {
        return Pattern.compile(pattern).matcher(testo).results().count();
    }
}
