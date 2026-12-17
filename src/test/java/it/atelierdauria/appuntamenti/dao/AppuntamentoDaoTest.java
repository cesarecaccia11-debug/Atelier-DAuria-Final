package it.atelierdauria.appuntamenti.dao;

import it.atelierdauria.appuntamenti.Appuntamento;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AppuntamentoDaoTest {
    @Test
    void annullamentoUsaIlClienteNelPredicatoEMantieneLaRiga() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new AppuntamentoDao(jdbc).annulla(91, 7);

        verify(jdbc).query(argThat(sql -> sql.contains("UPDATE dbo.Appuntamento SET Stato = N'ANNULLATO'")
                        && sql.contains("WHERE IdAppuntamento = ? AND IdCliente = ? AND Stato = N'CONFERMATO'")),
                org.mockito.ArgumentMatchers.<RowMapper<Appuntamento>>any(), eq(91L), eq(7L));
    }

    @ParameterizedTest
    @ValueSource(ints = {2601, 2627})
    void springTraduceLeCollisioniSqlServerComeDuplicateKey(int codiceSqlServer) {
        JdbcTemplate jdbc = new JdbcTemplate();
        SQLException errore = new SQLException("conflitto simulato", "23000", codiceSqlServer);
        assertThat(jdbc.getExceptionTranslator().translate("prenotazione", null, errore))
                .isInstanceOf(DuplicateKeyException.class);
    }
}
