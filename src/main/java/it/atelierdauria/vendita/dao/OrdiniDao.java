package it.atelierdauria.vendita.dao;

import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.vendita.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@Repository
public class OrdiniDao {
    private final JdbcTemplate db;
    private static final String CAMPI = """
            SELECT o.IdOrdine, CONCAT(u.Nome, ' ', u.Cognome) AS Cliente, o.DataOrdine, o.Importo, o.Stato
            """;
    private static final String TABELLE = " FROM dbo.Ordine o JOIN dbo.UtenteRegistrato u ON u.IdCliente=o.IdCliente ";
    private static final String RECENTI = " ORDER BY o.DataOrdine DESC,o.IdOrdine DESC";
    public OrdiniDao(JdbcTemplate db) { this.db = db; }
    private Ordine ordine(ResultSet rs, int n) throws SQLException {
        return new Ordine(rs.getString("IdOrdine"),rs.getString("Cliente"),
                rs.getObject("DataOrdine",LocalDateTime.class).toInstant(ZoneOffset.UTC),
                rs.getBigDecimal("Importo"),StatoOrdine.valueOf(rs.getString("Stato")));
    }
    public List<Ordine> delCliente(long cliente) {
        return db.query(CAMPI+TABELLE+" WHERE o.IdCliente=?"+RECENTI,this::ordine,cliente);
    }
    public List<Ordine> ricevuti() { return db.query(CAMPI+TABELLE+RECENTI,this::ordine); }

    public Optional<Ordine.Dettaglio> dettaglio(long id, Long cliente) {
        String sql = CAMPI + ", o.Destinatario,o.Indirizzo,o.NumeroCivico,o.CAP,o.Comune,o.Provincia,o.Telefono "
                + TABELLE + " WHERE o.IdOrdine=?";
        Object[] parametri = {id};
        if (cliente != null) {
            sql += " AND o.IdCliente=?";
            parametri = new Object[]{id,cliente};
        }
        var testata = db.query(sql,(rs,n) -> new Ordine.Dettaglio(ordine(rs,n),
                new Consegna(rs.getString("Destinatario"),rs.getString("Indirizzo"),rs.getString("NumeroCivico"),
                        rs.getString("CAP"),rs.getString("Comune"),rs.getString("Provincia"),rs.getString("Telefono")),
                List.of()),parametri).stream().findFirst();
        return testata.map(t -> new Ordine.Dettaglio(t.ordine(),t.consegna(),righe(id)));
    }
    private List<Ordine.Riga> righe(long id) {
        return db.query("""
                SELECT p.Nome,v.Taglia,r.Quantita,r.PrezzoAcquisto
                FROM dbo.RigaOrdine r JOIN dbo.VarianteProdotto v ON v.IdVariante=r.IdVariante
                JOIN dbo.Prodotto p ON p.IdProdotto=v.IdProdotto
                WHERE r.IdOrdine=? ORDER BY r.NumeroRiga
                """,(rs,n) -> new Ordine.Riga(rs.getString("Nome"),Taglia.valueOf(rs.getString("Taglia")),
                rs.getInt("Quantita"),rs.getBigDecimal("PrezzoAcquisto")),id);
    }
}
