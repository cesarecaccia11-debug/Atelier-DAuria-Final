package it.atelierdauria.database;

import it.atelierdauria.appuntamenti.dao.AppuntamentoDao;
import it.atelierdauria.catalogo.ProdottoInput;
import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.catalogo.TipoProdotto;
import it.atelierdauria.catalogo.dao.JdbcCatalogoDao;
import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import it.atelierdauria.utenti.service.Autenticazione.Ruolo;
import it.atelierdauria.utenti.service.DatiAggiornamentoProfilo;
import it.atelierdauria.vendita.Consegna;
import it.atelierdauria.vendita.StatoOrdine;
import it.atelierdauria.vendita.dao.CarrelloDao;
import it.atelierdauria.vendita.dao.CheckoutDao;
import it.atelierdauria.vendita.dao.OrdiniDao;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DaoJdbcTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @Test
    void catalogoFiltraConParametriECaricaLeVariantiDelProdotto() throws SQLException {
        var dao = new JdbcCatalogoDao(jdbc);
        var prodotto = mock(ResultSet.class);
        when(prodotto.getString("Tipo")).thenReturn("ABITO");
        when(prodotto.getString("IdProdotto")).thenReturn("demo");
        when(prodotto.getBigDecimal("Prezzo")).thenReturn(new BigDecimal("199.90"));
        when(prodotto.getLong("QuantitaTotale")).thenReturn(4L);
        var variante = mock(ResultSet.class);
        when(variante.getString("Taglia")).thenReturn("M");
        when(variante.getString("IdVariante")).thenReturn("demo-M");
        when(variante.getInt("QuantitàDisp")).thenReturn(4);
        when(variante.getBoolean("Attiva")).thenReturn(true);
        var termine = "O'Brien";
        var like = "%" + termine + "%";
        riga(prodotto, "p.Nome LIKE ?", 0, termine, like, like, like, like, like, like, like);
        assertThat(dao.cerca("  " + termine + " ", false)).singleElement()
                .satisfies(p -> assertThat(p.prezzo()).isEqualByComparingTo("199.90"));
        assertThat(dao.cerca(null, true)).isEmpty();
        verify(jdbc).query(contains("p.Nome LIKE ?"), any(RowMapper.class),
                eq(1), eq(""), eq("%%"), eq("%%"), eq("%%"), eq("%%"), eq("%%"), eq("%%"), eq("%%"));
        assertThat(dao.dettagli("inesistente", false)).isEmpty();
        verify(jdbc, never()).query(contains("FROM dbo.VarianteProdotto"), any(RowMapper.class), anyString(), anyInt());
        riga(prodotto, "p.IdProdotto = ?", "demo", 1);
        riga(variante, "FROM dbo.VarianteProdotto", "demo", 1);
        var dettaglio = dao.dettagli("demo", true).orElseThrow();
        assertThat(dettaglio.quantitaTotale()).isEqualTo(4);
        assertThat(dettaglio.varianti()).singleElement().satisfies(v -> {
            assertThat(v.idVariante()).isEqualTo("demo-M");
            assertThat(v.taglia()).isEqualTo(Taglia.M);
            assertThat(v.quantitaDisponibile()).isEqualTo(4);
        });
    }

    @Test
    void catalogoMantieneGliIdDelleTaglieEsistentiEDisattivaQuelleRimosse() throws SQLException {
        var dao = new JdbcCatalogoDao(jdbc);
        var input = new ProdottoInput(TipoProdotto.ABITO, " Ambra ", "Raso da sera", "Rosso", "Raso", null,
                BigDecimal.TEN, " Atelier ", " Sera ", null, List.of(
                new ProdottoInput.VarianteInput(Taglia.M, 3), new ProdottoInput.VarianteInput(Taglia.L, 0)));
        assertThat(dao.modifica("manca", input)).isFalse();
        verify(jdbc, never()).update(startsWith("DELETE FROM dbo.Abito"), anyString());
        var esistente = mock(ResultSet.class);
        when(esistente.getInt(1)).thenReturn(1);
        when(esistente.getString(1)).thenReturn("variante-storica");
        riga(esistente, "SELECT 1 FROM dbo.Prodotto", "abito");
        riga(esistente, "SELECT IdVariante FROM dbo.VarianteProdotto", "abito", "M");
        when(jdbc.update(startsWith("UPDATE dbo.Prodotto"), eq("ABITO"), eq("Ambra"), eq("Raso da sera"),
                eq("Rosso"), eq("Raso"), isNull(), eq(BigDecimal.TEN), eq("abito"))).thenReturn(1);
        assertThat(dao.modifica("abito", input)).isTrue();
        var ordine = inOrder(jdbc);
        ordine.verify(jdbc).update(startsWith("DELETE FROM dbo.Abito"), eq("abito"));
        ordine.verify(jdbc).update(startsWith("DELETE FROM dbo.Accessorio"), eq("abito"));
        ordine.verify(jdbc).update(startsWith("UPDATE dbo.Prodotto"), eq("ABITO"), eq("Ambra"),
                eq("Raso da sera"), eq("Rosso"), eq("Raso"), isNull(), eq(BigDecimal.TEN), eq("abito"));
        ordine.verify(jdbc).update(startsWith("INSERT INTO dbo.Abito"), eq("abito"), eq("Atelier"), eq("Sera"));
        ordine.verify(jdbc).update(contains("WHERE IdVariante = ?"), eq(3), eq("variante-storica"));
        ordine.verify(jdbc).update(startsWith("INSERT INTO dbo.VarianteProdotto"),
                anyString(), eq("abito"), eq("L"), eq(0));
        ordine.verify(jdbc).update(contains("Taglia NOT IN (?,?)"), eq("abito"), eq("M"), eq("L"));
    }

    @Test
    void catalogoInserisceAccessorioConLoStessoIdEDisattivaLeSueVarianti() {
        var dao = new JdbcCatalogoDao(jdbc);
        var input = new ProdottoInput(TipoProdotto.ACCESSORIO, "Foulard", null, null, null, null,
                BigDecimal.TEN, null, null, " Foulard ", List.of(new ProdottoInput.VarianteInput(Taglia.UNICA, 7)));
        var id = dao.inserisci(input);
        verify(jdbc).update(startsWith("INSERT INTO dbo.Prodotto"), eq(id), eq("ACCESSORIO"),
                eq("Foulard"), isNull(), isNull(), isNull(), isNull(), eq(BigDecimal.TEN));
        verify(jdbc).update(startsWith("INSERT INTO dbo.Accessorio"), eq(id), eq("Foulard"));
        verify(jdbc).update(startsWith("INSERT INTO dbo.VarianteProdotto"), anyString(), eq(id), eq("UNICA"), eq(7));
        assertThat(dao.disattiva("manca")).isFalse();
        when(jdbc.update("UPDATE dbo.Prodotto SET Attivo = 0 WHERE IdProdotto = ?", id)).thenReturn(1);
        assertThat(dao.disattiva(id)).isTrue();
        verify(jdbc).update("UPDATE dbo.VarianteProdotto SET Attiva = 0 WHERE IdProdotto = ?", id);
    }

    @Test
    void carrelloMappaRigheEIsolaLeScritturePerClienteEVariante() throws SQLException {
        var dao = new CarrelloDao(jdbc);
        var rs = mock(ResultSet.class);
        when(rs.getString("IdVariante")).thenReturn("v1");
        when(rs.getString("Taglia")).thenReturn("UNICA");
        when(rs.getString("img")).thenReturn("/images/atelier/seta.jpg");
        when(rs.getBigDecimal("Prezzo")).thenReturn(BigDecimal.TEN);
        when(rs.getInt("Quantita")).thenReturn(2);
        when(rs.getInt(1)).thenReturn(6);
        riga(rs, "v.[QuantitàDisp]>0");
        riga(rs, "WHERE r.IdCliente=?", 47L);
        riga(rs, "WHERE v.IdVariante=? AND p.Attivo=1", "v1");
        riga(rs, "SELECT Quantita FROM dbo.RigaCarrello", 47L, "v1");
        assertThat(dao.varianti()).singleElement().satisfies(v -> assertThat(v.taglia()).isEqualTo(Taglia.UNICA));
        assertThat(dao.righe(47)).singleElement().satisfies(r -> {
            assertThat(r.quantita()).isEqualTo(2);
            assertThat(r.variante().idVariante()).isEqualTo("v1");
        });
        assertThat(dao.disponibilita("v1")).isEqualTo(6);
        assertThat(dao.disponibilita("v2")).isZero();
        assertThat(dao.quantita(47, "v1")).isEqualTo(6);
        assertThat(dao.quantita(48, "v1")).isZero();
        dao.bloccaCarrello(47);
        dao.inserisci(47, "v1", 2);
        dao.modifica(47, "v1", 3);
        assertThat(dao.rimuovi(47, "v1")).isZero();
        verify(jdbc).update(contains("UPDLOCK,HOLDLOCK"), eq(47L), eq(47L));
        verify(jdbc).update(startsWith("INSERT INTO dbo.RigaCarrello"), eq(47L), eq("v1"), eq(2));
        verify(jdbc).update(contains("SET Quantita=? WHERE IdCliente=? AND IdVariante=?"), eq(3), eq(47L), eq("v1"));
        verify(jdbc).update(startsWith("DELETE FROM dbo.RigaCarrello WHERE IdCliente=? AND IdVariante=?"), eq(47L), eq("v1"));
    }

    @Test
    void ordiniIsolaIlDettaglioClienteEUsaIlPrezzoStorico() throws SQLException {
        var dao = new OrdiniDao(jdbc);
        var rs = mock(ResultSet.class);
        var data = LocalDateTime.of(2026, 12, 17, 15, 30);
        when(rs.getString("IdOrdine")).thenReturn("91");
        when(rs.getString("Stato")).thenReturn("CONFERMATO");
        when(rs.getString("Destinatario")).thenReturn("Ada Demo");
        when(rs.getString("Indirizzo")).thenReturn("Via di prova");
        when(rs.getString("NumeroCivico")).thenReturn("9");
        when(rs.getString("CAP")).thenReturn("00100");
        when(rs.getString("Comune")).thenReturn("Roma");
        when(rs.getString("Provincia")).thenReturn("RM");
        when(rs.getString("Telefono")).thenReturn("0600000");
        when(rs.getObject("DataOrdine", LocalDateTime.class)).thenReturn(data);
        when(rs.getString("Taglia")).thenReturn("M");
        when(rs.getInt("Quantita")).thenReturn(2);
        when(rs.getBigDecimal("PrezzoAcquisto")).thenReturn(new BigDecimal("49.90"));
        assertThat(dao.dettaglio(91, 48L)).isEmpty();
        verify(jdbc).query(contains("o.IdOrdine=? AND o.IdCliente=?"), any(RowMapper.class), eq(91L), eq(48L));
        verify(jdbc, never()).query(contains("FROM dbo.RigaOrdine"), any(RowMapper.class), anyLong());
        riga(rs, "o.IdOrdine=? AND o.IdCliente=?", 91L, 47L);
        riga(rs, "o.IdOrdine=?", 91L);
        riga(rs, "FROM dbo.RigaOrdine", 91L);
        riga(rs, "WHERE o.IdCliente=?", 47L);
        riga(rs, "ORDER BY o.DataOrdine DESC,o.IdOrdine DESC");
        var dettaglio = dao.dettaglio(91, 47L).orElseThrow();
        assertThat(dettaglio.consegna().destinatario()).isEqualTo("Ada Demo");
        assertThat(dettaglio.righe()).singleElement().satisfies(r ->
                assertThat(r.prezzoAcquisto()).isEqualByComparingTo("49.90"));
        assertThat(dao.dettaglio(91, null)).contains(dettaglio);
        assertThat(dao.ricevuti()).containsExactly(dettaglio.ordine());
        assertThat(dao.delCliente(47)).containsExactly(dettaglio.ordine());
        assertThat(dettaglio.ordine().stato()).isEqualTo(StatoOrdine.CONFERMATO);
        assertThat(dettaglio.ordine().dataOrdine()).isEqualTo(data.toInstant(ZoneOffset.UTC));
    }

    @Test
    void checkoutMappaEsitiSqlEChiudeRisultatoEStatement() throws SQLException {
        var conn = mock(Connection.class);
        var stmt = mock(CallableStatement.class);
        var rs = mock(ResultSet.class);
        when(conn.getAutoCommit()).thenReturn(true);
        when(conn.prepareCall("{call dbo.InoltraOrdine(?,?,?,?,?,?,?,?)}")).thenReturn(stmt);
        when(stmt.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true, true, false);
        when(rs.getObject("IdOrdine", Long.class)).thenReturn(91L, (Long) null);
        when(rs.getString("IdVarianteNonDisponibile")).thenReturn(null, "v1");
        when(rs.getObject("QuantitaDisponibile", Integer.class)).thenReturn(null, 2);
        var dao = new CheckoutDao(new JdbcTemplate(new SingleConnectionDataSource(conn, true)));
        var consegna = new Consegna("Ada", "Via dell'Olmo", "9", "00100", "Roma", "RM", "0600000");
        assertThat(dao.inoltra(47, consegna)).isEqualTo(new CheckoutDao.Esito(91L, null, null));
        var ordine = inOrder(stmt, rs);
        ordine.verify(stmt).setQueryTimeout(30);
        ordine.verify(stmt).setLong(1, 47);
        ordine.verify(stmt).setNString(2, "Ada");
        ordine.verify(stmt).setNString(3, "Via dell'Olmo");
        ordine.verify(stmt).setNString(4, "9");
        ordine.verify(stmt).setNString(5, "00100");
        ordine.verify(stmt).setNString(6, "Roma");
        ordine.verify(stmt).setNString(7, "RM");
        ordine.verify(stmt).setNString(8, "0600000");
        ordine.verify(rs).close();
        ordine.verify(stmt).close();
        assertThat(dao.inoltra(47, consegna)).isEqualTo(new CheckoutDao.Esito(null, "v1", 2));
        assertThatThrownBy(() -> dao.inoltra(47, consegna)).isInstanceOf(DataAccessException.class)
                .hasRootCauseMessage("Esito del checkout assente");
        when(conn.getAutoCommit()).thenReturn(false);
        assertThatThrownBy(() -> dao.inoltra(47, consegna)).isInstanceOf(DataAccessException.class)
                .hasRootCauseMessage("Checkout fuori autocommit");
        verify(conn, times(3)).prepareCall(anyString());
    }

    @Test
    void appuntamentiMappaOccupazioneECircoscriveLetturaEAnnullamento() throws SQLException {
        var dao = new AppuntamentoDao(jdbc);
        var data = LocalDate.of(2026, 12, 17);
        var fascia = data.atTime(10, 30);
        var rs = mock(ResultSet.class);
        when(rs.getObject("DataOra", LocalDateTime.class)).thenReturn(fascia);
        when(rs.getString("Stato")).thenReturn("CONFERMATO");
        when(rs.getLong("IdAppuntamento")).thenReturn(91L);
        when(rs.getLong("IdCliente")).thenReturn(47L);
        riga(rs, "Sede = ? AND DataOra >= ? AND DataOra <= ?", "Atelier", data.atStartOfDay(), data.atTime(23, 59));
        riga(rs, "SELECT IdCliente, ?, ?, ?, N'CONFERMATO'", "Atelier", fascia, null, 47L);
        riga(rs, "WHERE IdAppuntamento = ? AND IdCliente = ?", 91L, 47L);
        assertThat(dao.orariOccupati("Atelier", data)).containsExactly(LocalTime.of(10, 30));
        assertThat(dao.inserisci(47, "Atelier", fascia, null)).contains(dao.delCliente(91, 47).orElseThrow());
        assertThat(dao.delCliente(91, 48)).isEmpty();
        assertThat(dao.annulla(91, 48)).isEmpty();
        verify(jdbc).query(contains("AND IdCliente = ? AND Stato = N'CONFERMATO'"),
                any(RowMapper.class), eq(91L), eq(48L));
        when(jdbc.query(contains("INSERT INTO dbo.Appuntamento"), any(RowMapper.class), eq("Atelier"),
                eq(fascia), isNull(), eq(48L))).thenThrow(new DuplicateKeyException("fascia già confermata"));
        assertThatThrownBy(() -> dao.inserisci(48, "Atelier", fascia, null)).isInstanceOf(DuplicateKeyException.class);
        riga(rs, "WITH (UPDLOCK) WHERE IdAppuntamento = ?", 91L);
        var daSpostare = dao.bloccaPerModifica(91).orElseThrow();
        assertThat(daSpostare.dataOra()).isEqualTo(fascia);
        when(jdbc.queryForObject(contains("SET DataOra = ?"), any(RowMapper.class),
                eq(fascia.plusMinutes(30)), eq(91L))).thenAnswer(invocazione -> {
            when(rs.getObject("DataOra", LocalDateTime.class)).thenReturn(fascia.plusMinutes(30));
            return invocazione.<RowMapper<?>>getArgument(1).mapRow(rs, 0);
        });
        assertThat(dao.sposta(91, fascia.plusMinutes(30)).dataOra()).isEqualTo(fascia.plusMinutes(30));
    }

    @Test
    void utentiMappaIdentitaEProfiloEVerificaGliAccountAttivi() throws SQLException {
        var dao = new UtenteRegistratoDao(jdbc);
        String email = "ada@example.invalid";
        var rs = mock(ResultSet.class);
        when(rs.getString("Identificativo")).thenReturn("47");
        when(rs.getString("Ruolo")).thenReturn("CLIENTE");
        when(rs.getString("Email")).thenReturn(email);
        when(rs.getLong("IdCliente")).thenReturn(47L);
        when(rs.getDate("DataDiNascita")).thenReturn(Date.valueOf("2000-01-02"));
        riga(rs, "UNION ALL", email, email);
        riga(rs, "WHERE IdCliente = ? AND Attivo = 1", 47L);
        assertThat(dao.trovaCredenziale(email)).isPresent().get()
                .satisfies(c -> assertThat(c.ruolo()).isEqualTo(Ruolo.CLIENTE));
        assertThat(dao.trovaProfilo("47")).isPresent().get().satisfies(p -> {
            assertThat(p.idCliente()).isEqualTo("47");
            assertThat(p.dataDiNascita()).isEqualTo(LocalDate.of(2000, 1, 2));
        });
        assertThat(dao.trovaProfilo("48")).isEmpty();
        when(jdbc.queryForObject(contains("AND IdCliente <> ?"), eq(Integer.class),
                eq(email), eq(47L), eq(email))).thenReturn(1);
        assertThat(dao.emailInUsoPerAltroCliente(email, "47")).isTrue();
        assertThat(dao.emailInUso("nuova@example.invalid")).isFalse();
        when(jdbc.queryForObject(contains("WHERE CF = ? AND Ruolo"), eq(Integer.class), eq("CF-TEST"))).thenReturn(1);
        when(jdbc.queryForObject(contains("WHERE IdCliente = ? AND Attivo"), eq(Integer.class), eq(47L))).thenReturn(0);
        assertThat(dao.identitaAttiva("CF-TEST", Ruolo.AMMINISTRATORE)).isTrue();
        assertThat(dao.identitaAttiva("47", Ruolo.CLIENTE)).isFalse();
        when(jdbc.update(contains("UPDATE dbo.UtenteRegistrato SET Attivo = 0"), eq(47L))).thenReturn(1, 0);
        assertThat(dao.disattivaCliente("47")).isTrue();
        assertThat(dao.disattivaCliente("47")).isFalse();
        var data = LocalDate.of(2000, 1, 2);
        var dati = new DatiAggiornamentoProfilo(" " + email + " ", " Ada ", " Demo ", " +39 ",
                " 0600000 ", " Via Test ", data, null, null, null);
        when(jdbc.update(contains("PasswordHash = COALESCE(?, PasswordHash)"), eq(email), eq("Ada"),
                eq("Demo"), eq(Date.valueOf(data)), eq("Via Test"), eq("+39"), eq("0600000"), isNull(),
                eq(47L))).thenReturn(1);
        assertThat(dao.aggiornaProfilo("47", dati, null)).isEqualTo(1);
        assertThat(dao.aggiornaProfilo("48", dati, null)).isZero();
    }

    private void riga(ResultSet rs, String frammentoSql, Object... parametri) {
        var stub = doAnswer(invocazione -> List.of(invocazione.<RowMapper<?>>getArgument(1).mapRow(rs, 0))).when(jdbc);
        if (parametri.length == 0) {
            stub.query(contains(frammentoSql), org.mockito.ArgumentMatchers.<RowMapper<Object>>any());
            return;
        }
        stub.query(contains(frammentoSql), org.mockito.ArgumentMatchers.<RowMapper<Object>>any(),
                java.util.Arrays.stream(parametri).map(value -> eq(value)).toArray());
    }
}
