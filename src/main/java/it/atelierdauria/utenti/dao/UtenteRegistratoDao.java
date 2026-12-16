package it.atelierdauria.utenti.dao;

import it.atelierdauria.utenti.service.Autenticazione;
import it.atelierdauria.utenti.service.CredenzialeAccount;
import it.atelierdauria.utenti.service.DatiAggiornamentoProfilo;
import it.atelierdauria.utenti.service.DatiRegistrazioneCliente;
import it.atelierdauria.utenti.service.ProfiloCliente;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
public class UtenteRegistratoDao {
    private final JdbcTemplate jdbcTemplate;

    public UtenteRegistratoDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public String creaCliente(DatiRegistrazioneCliente dati, String passwordHash) {
        Long id = jdbcTemplate.queryForObject("""
                INSERT INTO dbo.UtenteRegistrato
                    (Email, Nome, Cognome, PasswordHash, DataDiNascita, Indirizzo,
                     PrefissoTelefonico, Telefono)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?);
                SELECT CONVERT(bigint, SCOPE_IDENTITY());
                """, Long.class,
                dati.email().trim(), dati.nome().trim(), dati.cognome().trim(), passwordHash,
                Date.valueOf(dati.dataDiNascita()), dati.indirizzo().trim(),
                dati.prefissoTelefonico().trim(), dati.telefono().trim());
        if (id == null) {
            throw new IllegalStateException("Il database non ha restituito l'identificativo cliente.");
        }
        return id.toString();
    }

    public boolean emailInUso(String email) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT (SELECT COUNT(*) FROM dbo.UtenteRegistrato WHERE Email = ?)
                     + (SELECT COUNT(*) FROM dbo.Amministratore WHERE Email = ?)
                """, Integer.class, email, email);
        return count != null && count > 0;
    }

    public boolean emailInUsoPerAltroCliente(String email, String idCliente) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT (SELECT COUNT(*) FROM dbo.UtenteRegistrato WHERE Email = ? AND IdCliente <> ?)
                     + (SELECT COUNT(*) FROM dbo.Amministratore WHERE Email = ?)
                """, Integer.class, email, Long.parseLong(idCliente), email);
        return count != null && count > 0;
    }

    public Optional<CredenzialeAccount> trovaCredenziale(String email) {
        List<CredenzialeAccount> account = jdbcTemplate.query("""
                SELECT CONVERT(nvarchar(30), IdCliente) AS Identificativo,
                       PasswordHash, N'CLIENTE' AS Ruolo, Attivo
                FROM dbo.UtenteRegistrato
                WHERE Email = ?
                UNION ALL
                SELECT CF AS Identificativo, PasswordHash, Ruolo, CONVERT(bit, 1) AS Attivo
                FROM dbo.Amministratore
                WHERE Email = ?
                """, (rs, rowNum) -> new CredenzialeAccount(
                rs.getString("Identificativo"), rs.getString("PasswordHash"),
                Autenticazione.Ruolo.valueOf(rs.getString("Ruolo")), rs.getBoolean("Attivo")), email, email);
        return account.stream().findFirst();
    }

    public Optional<ProfiloCliente> trovaProfilo(String idCliente) {
        List<ProfiloCliente> profili = jdbcTemplate.query("""
                SELECT IdCliente, Email, Nome, Cognome, DataDiNascita,
                       Indirizzo, PrefissoTelefonico, Telefono
                FROM dbo.UtenteRegistrato
                WHERE IdCliente = ? AND Attivo = 1
                """, this::mappaProfilo, Long.parseLong(idCliente));
        return profili.stream().findFirst();
    }

    public int aggiornaProfilo(String idCliente, DatiAggiornamentoProfilo dati, String nuovoPasswordHash) {
        return jdbcTemplate.update("""
                UPDATE dbo.UtenteRegistrato
                SET Email = ?, Nome = ?, Cognome = ?, DataDiNascita = ?, Indirizzo = ?,
                    PrefissoTelefonico = ?, Telefono = ?,
                    PasswordHash = COALESCE(?, PasswordHash)
                WHERE IdCliente = ? AND Attivo = 1
                """, dati.email().trim(), dati.nome().trim(), dati.cognome().trim(),
                Date.valueOf(dati.dataDiNascita()), dati.indirizzo().trim(),
                dati.prefissoTelefonico().trim(), dati.telefono().trim(), nuovoPasswordHash,
                Long.parseLong(idCliente));
    }

    public boolean disattivaCliente(String idCliente) {
        return jdbcTemplate.update("""
                UPDATE dbo.UtenteRegistrato SET Attivo = 0
                WHERE IdCliente = ? AND Attivo = 1
                """, Long.parseLong(idCliente)) == 1;
    }

    public boolean identitaAttiva(String identificativo, Autenticazione.Ruolo ruolo) {
        String sql = ruolo == Autenticazione.Ruolo.CLIENTE
                ? "SELECT COUNT(*) FROM dbo.UtenteRegistrato WHERE IdCliente = ? AND Attivo = 1"
                : "SELECT COUNT(*) FROM dbo.Amministratore WHERE CF = ? AND Ruolo = N'AMMINISTRATORE'";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class,
                ruolo == Autenticazione.Ruolo.CLIENTE ? Long.parseLong(identificativo) : identificativo);
        return count != null && count > 0;
    }

    private ProfiloCliente mappaProfilo(ResultSet rs, int rowNum) throws SQLException {
        return new ProfiloCliente(Long.toString(rs.getLong("IdCliente")), rs.getString("Email"),
                rs.getString("Nome"), rs.getString("Cognome"), rs.getDate("DataDiNascita").toLocalDate(),
                rs.getString("Indirizzo"), rs.getString("PrefissoTelefonico"), rs.getString("Telefono"));
    }
}
