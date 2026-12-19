package it.atelierdauria.utenti.dao;

import it.atelierdauria.utenti.service.DatiRegistrazioneCliente;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RegistrazioneJdbcTest {
    @Test
    void inserimentoUsaIlConteggioJdbcERecuperaLaChiaveSeparatamente() throws Exception {
        var connessione = mock(Connection.class);
        var inserimento = mock(PreparedStatement.class);
        var chiavi = mock(ResultSet.class);
        var colonne = mock(ResultSetMetaData.class);
        String hash = "$argon2id$fixture";
        when(connessione.prepareStatement(contains("INSERT INTO dbo.UtenteRegistrato"),
                eq(Statement.RETURN_GENERATED_KEYS))).thenReturn(inserimento);
        when(inserimento.executeUpdate()).thenReturn(1);
        when(inserimento.getGeneratedKeys()).thenReturn(chiavi);
        when(chiavi.getMetaData()).thenReturn(colonne);
        when(colonne.getColumnCount()).thenReturn(1);
        when(colonne.getColumnLabel(1)).thenReturn("GENERATED_KEYS");
        when(chiavi.next()).thenReturn(true, false, false);
        when(chiavi.getObject(1)).thenReturn(new BigDecimal("47"));
        var dao = new UtenteRegistratoDao(new JdbcTemplate(new SingleConnectionDataSource(connessione, true)));
        var richiesta = new DatiRegistrazioneCliente("prova@example.invalid", "Nome", "Cognome", "+39", "12345",
                "Via Test", LocalDate.of(2000, 1, 1), null, null);

        assertThat(dao.creaCliente(richiesta, hash)).isEqualTo("47");
        verify(inserimento).setNString(4, hash);
        verify(inserimento, never()).executeQuery();

        assertThatThrownBy(() -> dao.creaCliente(richiesta, hash)).isInstanceOf(DataRetrievalFailureException.class);
    }
}
