package it.atelierdauria.vendita.dao;

import it.atelierdauria.vendita.Consegna;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.SQLException;

@Repository
public class CheckoutDao {
    private final JdbcTemplate db;
    public CheckoutDao(JdbcTemplate db) { this.db = db; }
    public record Esito(Long ordine, Long variante, Integer disponibili) {}
    public Esito inoltra(long cliente, Consegna dati) {
        return db.execute((ConnectionCallback<Esito>) conn -> {
            if (!conn.getAutoCommit()) throw new SQLException("Checkout fuori autocommit", "25000", 51002);
            try (var stmt = conn.prepareCall("{call dbo.InoltraOrdine(?,?,?,?,?,?,?,?)}")) {
                stmt.setQueryTimeout(30);
                stmt.setLong(1,cliente);
                stmt.setNString(2,dati.destinatario());
                stmt.setNString(3,dati.indirizzo());
                stmt.setNString(4,dati.numeroCivico());
                stmt.setNString(5,dati.cap());
                stmt.setNString(6,dati.comune());
                stmt.setNString(7,dati.provincia());
                stmt.setNString(8,dati.telefono());
                try (var rs = stmt.executeQuery()) {
                    if (!rs.next()) throw new SQLException("Esito del checkout assente");
                    return new Esito(rs.getObject("IdOrdine", Long.class),
                            rs.getObject("IdVarianteNonDisponibile", Long.class),
                            rs.getObject("QuantitaDisponibile", Integer.class));
                }
            }
        });
    }
}
