package it.atelierdauria.database;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class AggiornamentoSelettivoSqlTest {
    private static final Path AZURE = Path.of("database", "azure-editor");
    private static final List<String> TABELLE = List.of(
            "Prodotto", "Abito", "Accessorio", "VarianteProdotto", "RigaCarrello", "RigaOrdine");

    @Test
    void ricreaEsattamenteLeSeiTabelleConIlDdlApprovato() throws IOException {
        String script = leggi("06_aggiornamento_selettivo_catalogo.sql");
        String ddl = leggi("01_schema_per_editor_azure.sql");
        assertThat(nomi(script, "(?m)^\\s*CREATE TABLE dbo\\.(\\w+)")).containsExactlyElementsOf(TABELLE);
        assertThat(nomi(script, "(?m)^\\s*DROP TABLE dbo\\.(\\w+)"))
                .containsExactly("RigaOrdine", "RigaCarrello", "VarianteProdotto", "Abito", "Accessorio", "Prodotto");
        for (String nome : TABELLE) {
            var tabella = Pattern.compile("(?ms)^CREATE TABLE dbo\\." + nome + " \\(.*?^\\);").matcher(ddl);
            assertThat(tabella.find()).isTrue();
            assertThat(script).contains(tabella.group().replace("'", "''"));
        }
        assertThat(script)
                .doesNotContain("IDENTITY_INSERT", "CHECKIDENT", "DROP VIEW", "DROP PROCEDURE", "CREATE TRIGGER")
                .contains("IX_RigaCarrello_Variante", "IX_RigaOrdine_Variante");
    }

    @Test
    void aggiornamentoMantieneICorpiApprovatiPerVistaECheckout() throws IOException {
        String script = leggi("06_aggiornamento_selettivo_catalogo.sql");
        var vista = Pattern.compile("(?ms)^    EXEC sys\\.sp_executesql N'CREATE VIEW .*?^GROUP BY p\\.IdProdotto;';")
                .matcher(leggi("01_schema_per_editor_azure.sql"));
        var procedura = Pattern.compile("(?ms)^EXEC sys\\.sp_executesql N'CREATE PROCEDURE .*?^END;';")
                .matcher(leggi("02_inoltro_ordine_per_editor_azure.sql"));
        assertThat(vista.find()).isTrue();
        assertThat(procedura.find()).isTrue();
        assertThat(script).contains(vista.group().replace("CREATE VIEW", "ALTER VIEW"),
                procedura.group().replace("CREATE PROCEDURE", "ALTER PROCEDURE"));
    }

    @Test
    void leChiaviAtteseDopoCorrispondonoAlDdlEGuardiePrecedonoLeModifiche() throws IOException {
        String script = leggi("06_aggiornamento_selettivo_catalogo.sql");
        String ddl = leggi("01_schema_per_editor_azure.sql");
        List<String> chiaviFinali = nomi(script, "(?m)^    \\(N'(FK_\\w+)'.*, [01], 1\\)[,;]");
        assertThat(chiaviFinali).hasSize(13)
                .containsExactlyInAnyOrderElementsOf(nomi(ddl, "CONSTRAINT (FK_\\w+) FOREIGN KEY"));
        assertThat(script).contains("(N'UtenteRegistrato', 2, 0)")
                .containsSubsequence("DECLARE @ConfermaCommit nvarchar(80) = NULL",
                        "BEGIN TRANSACTION;", "WITH (TABLOCKX, HOLDLOCK)", "IF @Righe <> @Attese",
                        "PresentePrima = 1", "DROP TABLE dbo.RigaOrdine;", "PresenteDopo = 1",
                        "IF @ConfermaCommit IS NULL", "ROLLBACK TRANSACTION;", "COMMIT TRANSACTION;");
    }

    private static List<String> nomi(String testo, String pattern) {
        return Pattern.compile(pattern).matcher(testo).results().map(risultato -> risultato.group(1)).toList();
    }

    private static String leggi(String file) throws IOException {
        return Files.readString(AZURE.resolve(file)).replace("\r\n", "\n");
    }
}
