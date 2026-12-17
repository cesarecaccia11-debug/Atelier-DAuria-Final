package it.atelierdauria.appuntamenti.dao;

import it.atelierdauria.appuntamenti.Appuntamento;
import it.atelierdauria.appuntamenti.StatoAppuntamento;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public class AppuntamentoDao {
    private static final String SELEZIONA = """
            SELECT IdAppuntamento, IdCliente, Sede, DataOra, Nota, Stato
            FROM dbo.Appuntamento
            """;
    private static final RowMapper<Appuntamento> APPUNTAMENTO = (rs, row) -> new Appuntamento(
            rs.getLong("IdAppuntamento"), rs.getLong("IdCliente"), rs.getString("Sede"),
            rs.getObject("DataOra", LocalDateTime.class), rs.getString("Nota"),
            StatoAppuntamento.valueOf(rs.getString("Stato")));

    private final JdbcTemplate jdbc;

    public AppuntamentoDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Set<LocalTime> orariOccupati(String sede, LocalDate data) {
        return new HashSet<>(jdbc.query("""
                SELECT DataOra FROM dbo.Appuntamento
                WHERE Sede = ? AND DataOra >= ? AND DataOra <= ? AND Stato = N'CONFERMATO'
                """, (rs, row) -> rs.getObject("DataOra", LocalDateTime.class).toLocalTime(),
                sede, data.atStartOfDay(), data.atTime(23, 59)));
    }

    public Optional<Appuntamento> inserisci(long idCliente, String sede, LocalDateTime dataOra, String nota) {
        return jdbc.query("""
                INSERT INTO dbo.Appuntamento (IdCliente, Sede, DataOra, Nota, Stato)
                OUTPUT inserted.IdAppuntamento, inserted.IdCliente, inserted.Sede,
                       inserted.DataOra, inserted.Nota, inserted.Stato
                SELECT IdCliente, ?, ?, ?, N'CONFERMATO'
                FROM dbo.UtenteRegistrato WITH (HOLDLOCK)
                WHERE IdCliente = ? AND Attivo = 1
                """, APPUNTAMENTO, sede, dataOra, nota, idCliente).stream().findFirst();
    }

    public List<Appuntamento> delCliente(long idCliente) {
        return jdbc.query(SELEZIONA + """
                WHERE IdCliente = ?
                ORDER BY DataOra DESC, IdAppuntamento DESC
                """, APPUNTAMENTO, idCliente);
    }

    public Optional<Appuntamento> delCliente(long id, long idCliente) {
        return jdbc.query(SELEZIONA + "WHERE IdAppuntamento = ? AND IdCliente = ?", APPUNTAMENTO, id, idCliente)
                .stream().findFirst();
    }

    public Optional<Appuntamento> annulla(long id, long idCliente) {
        return jdbc.query("""
                UPDATE dbo.Appuntamento SET Stato = N'ANNULLATO'
                OUTPUT inserted.IdAppuntamento, inserted.IdCliente, inserted.Sede,
                       inserted.DataOra, inserted.Nota, inserted.Stato
                WHERE IdAppuntamento = ? AND IdCliente = ? AND Stato = N'CONFERMATO'
                """, APPUNTAMENTO, id, idCliente).stream().findFirst();
    }

    public List<Appuntamento> tutti() {
        return jdbc.query(SELEZIONA + "ORDER BY DataOra DESC, IdAppuntamento DESC", APPUNTAMENTO);
    }

    public Optional<Appuntamento> cerca(long id) {
        return jdbc.query(SELEZIONA + "WHERE IdAppuntamento = ?", APPUNTAMENTO, id).stream().findFirst();
    }

    public Optional<Appuntamento> bloccaPerModifica(long id) {
        return jdbc.query(SELEZIONA + "WITH (UPDLOCK) WHERE IdAppuntamento = ?", APPUNTAMENTO, id)
                .stream().findFirst();
    }

    public Appuntamento sposta(long id, LocalDateTime dataOra) {
        return jdbc.queryForObject("""
                UPDATE dbo.Appuntamento SET DataOra = ?
                OUTPUT inserted.IdAppuntamento, inserted.IdCliente, inserted.Sede,
                       inserted.DataOra, inserted.Nota, inserted.Stato
                WHERE IdAppuntamento = ? AND Stato = N'CONFERMATO'
                """, APPUNTAMENTO, dataOra, id);
    }
}
