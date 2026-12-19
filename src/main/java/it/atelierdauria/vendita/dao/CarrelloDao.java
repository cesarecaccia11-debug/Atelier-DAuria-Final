package it.atelierdauria.vendita.dao;

import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.vendita.Carrello.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

@Repository
public class CarrelloDao {
    private final JdbcTemplate db;
    public CarrelloDao(JdbcTemplate db) { this.db = db; }

    private Variante variante(ResultSet rs) throws SQLException {
        return new Variante(rs.getString("IdVariante"), rs.getString("Nome"),
                Taglia.valueOf(rs.getString("Taglia")), rs.getBigDecimal("Prezzo"), rs.getString("img"));
    }
    public List<Variante> varianti() {
        return db.query("""
                SELECT v.IdVariante, p.Nome, v.Taglia, p.Prezzo, p.img
                FROM dbo.VarianteProdotto v JOIN dbo.Prodotto p ON p.IdProdotto=v.IdProdotto
                WHERE v.Attiva=1 AND p.Attivo=1 AND v.[QuantitàDisp]>0
                ORDER BY p.Nome, v.IdVariante
                """, (rs, n) -> variante(rs));
    }
    public List<Riga> righe(long cliente) {
        return db.query("""
                SELECT v.IdVariante, p.Nome, v.Taglia, p.Prezzo, p.img, r.Quantita
                FROM dbo.RigaCarrello r JOIN dbo.VarianteProdotto v ON v.IdVariante=r.IdVariante
                JOIN dbo.Prodotto p ON p.IdProdotto=v.IdProdotto
                WHERE r.IdCliente=? ORDER BY r.IdVariante
                """, (rs, n) -> new Riga(variante(rs), rs.getInt("Quantita")), cliente);
    }
    public void bloccaCarrello(long cliente) {
        db.update("""
                INSERT INTO dbo.Carrello(IdCliente)
                SELECT ? WHERE NOT EXISTS (SELECT 1 FROM dbo.Carrello WITH (UPDLOCK,HOLDLOCK) WHERE IdCliente=?)
                """, cliente, cliente);
    }
    public int disponibilita(String id) {
        return db.query("""
                SELECT v.[QuantitàDisp] FROM dbo.VarianteProdotto v WITH (HOLDLOCK)
                JOIN dbo.Prodotto p WITH (HOLDLOCK) ON p.IdProdotto=v.IdProdotto
                WHERE v.IdVariante=? AND p.Attivo=1 AND v.Attiva=1
                """, (rs,n) -> rs.getInt(1), id).stream().findFirst().orElse(0);
    }
    public int quantita(long cliente, String id) {
        return db.query("SELECT Quantita FROM dbo.RigaCarrello WHERE IdCliente=? AND IdVariante=?",
                (rs,n) -> rs.getInt(1), cliente, id).stream().findFirst().orElse(0);
    }
    public void inserisci(long cliente, String id, int q) {
        db.update("INSERT INTO dbo.RigaCarrello(IdCliente,IdVariante,Quantita) VALUES (?,?,?)", cliente,id,q);
    }
    public void modifica(long cliente, String id, int q) {
        db.update("UPDATE dbo.RigaCarrello SET Quantita=? WHERE IdCliente=? AND IdVariante=?", q,cliente,id);
    }
    public int rimuovi(long cliente,String id) {
        return db.update("DELETE FROM dbo.RigaCarrello WHERE IdCliente=? AND IdVariante=?", cliente,id);
    }
}
