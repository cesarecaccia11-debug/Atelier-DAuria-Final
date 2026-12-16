package it.atelierdauria.catalogo.dao;

import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.ProdottoInput;
import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.catalogo.TipoProdotto;
import it.atelierdauria.catalogo.VarianteCatalogo;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** DAO basato sulle colonne e sui vincoli reali di database/01_schema.sql. */
@Repository
public class JdbcCatalogoDao implements CatalogoDao {
    private static final String PRODOTTO_SELECT = """
            SELECT p.IdProdotto, p.Tipo, p.Nome, p.Descrizione, p.Colore, p.Materiale,
                   p.Immagine, p.Prezzo, p.Attivo, a.Designer, a.Stile,
                   COALESCE((SELECT SUM(CONVERT(BIGINT, v.QuantitaDisponibile))
                             FROM dbo.VarianteProdotto v
                             WHERE v.IdProdotto = p.IdProdotto AND v.Attiva = 1), CONVERT(BIGINT, 0)) AS QuantitaTotale
            FROM dbo.Prodotto p
            LEFT JOIN dbo.Abito a ON a.IdProdotto = p.IdProdotto
            """;

    private static final RowMapper<ProdottoCatalogo> PRODOTTO_MAPPER = (rs, row) -> new ProdottoCatalogo(
            rs.getLong("IdProdotto"), TipoProdotto.valueOf(rs.getString("Tipo")), rs.getString("Nome"),
            rs.getString("Descrizione"), rs.getString("Colore"), rs.getString("Materiale"),
            rs.getString("Immagine"), rs.getBigDecimal("Prezzo"), rs.getBoolean("Attivo"),
            rs.getString("Designer"), rs.getString("Stile"), List.of(), rs.getLong("QuantitaTotale"));

    private final JdbcTemplate jdbc;

    public JdbcCatalogoDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ProdottoCatalogo> cerca(String testo, boolean includiDisattivi) {
        String termine = testo == null ? "" : testo.trim();
        String like = "%" + termine + "%";
        return jdbc.query(PRODOTTO_SELECT + """
                WHERE (? = 1 OR p.Attivo = 1)
                  AND (? = N'' OR p.Nome LIKE ? OR COALESCE(p.Descrizione, N'') LIKE ?
                       OR COALESCE(p.Colore, N'') LIKE ? OR COALESCE(p.Materiale, N'') LIKE ?
                       OR COALESCE(a.Designer, N'') LIKE ? OR COALESCE(a.Stile, N'') LIKE ?)
                ORDER BY p.Nome, p.IdProdotto
                """, PRODOTTO_MAPPER,
                includiDisattivi ? 1 : 0, termine, like, like, like, like, like, like);
    }

    @Override
    public Optional<ProdottoCatalogo> dettagli(long idProdotto, boolean includiDisattivi) {
        List<ProdottoCatalogo> risultati = jdbc.query(PRODOTTO_SELECT + """
                WHERE p.IdProdotto = ? AND (? = 1 OR p.Attivo = 1)
                """, PRODOTTO_MAPPER, idProdotto, includiDisattivi ? 1 : 0);
        if (risultati.isEmpty()) return Optional.empty();
        ProdottoCatalogo prodotto = risultati.getFirst();
        List<VarianteCatalogo> varianti = jdbc.query("""
                SELECT IdVariante, Taglia, QuantitaDisponibile, Attiva
                FROM dbo.VarianteProdotto
                WHERE IdProdotto = ? AND (? = 1 OR Attiva = 1)
                ORDER BY CASE Taglia WHEN N'XS' THEN 1 WHEN N'S' THEN 2 WHEN N'M' THEN 3
                         WHEN N'L' THEN 4 WHEN N'XL' THEN 5 WHEN N'XXL' THEN 6 ELSE 7 END
                """, (rs, row) -> new VarianteCatalogo(rs.getLong("IdVariante"),
                Taglia.valueOf(rs.getString("Taglia")), rs.getInt("QuantitaDisponibile"), rs.getBoolean("Attiva")),
                idProdotto, includiDisattivi ? 1 : 0);
        return Optional.of(new ProdottoCatalogo(prodotto.idProdotto(), prodotto.tipo(), prodotto.nome(),
                prodotto.descrizione(), prodotto.colore(), prodotto.materiale(), prodotto.immagine(),
                prodotto.prezzo(), prodotto.attivo(), prodotto.designer(), prodotto.stile(), varianti,
                prodotto.quantitaTotale()));
    }

    @Override
    public long inserisci(ProdottoInput input) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO dbo.Prodotto (Tipo, Nome, Descrizione, Colore, Materiale, Immagine, Prezzo)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, new String[]{"IdProdotto"});
            statement.setString(1, input.tipo().name());
            statement.setString(2, input.nome().trim());
            statement.setString(3, input.descrizione());
            statement.setString(4, input.colore());
            statement.setString(5, input.materiale());
            statement.setString(6, input.immagine());
            statement.setBigDecimal(7, input.prezzo());
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) throw new IllegalStateException("SQL Server non ha restituito l'identificativo prodotto.");
        long idProdotto = key.longValue();
        salvaSottotipo(idProdotto, input);
        for (ProdottoInput.VarianteInput variante : input.varianti()) inserisciVariante(idProdotto, variante);
        return idProdotto;
    }

    @Override
    public boolean modifica(long idProdotto, ProdottoInput input) {
        List<Integer> esistente = jdbc.query("""
                SELECT 1 FROM dbo.Prodotto WITH (UPDLOCK, HOLDLOCK) WHERE IdProdotto = ?
                """, (rs, row) -> rs.getInt(1), idProdotto);
        if (esistente.isEmpty()) return false;
        rimuoviSottotipi(idProdotto);
        int aggiornate = jdbc.update("""
                UPDATE dbo.Prodotto
                SET Tipo = ?, Nome = ?, Descrizione = ?, Colore = ?, Materiale = ?, Immagine = ?, Prezzo = ?, Attivo = 1
                WHERE IdProdotto = ?
                """, input.tipo().name(), input.nome().trim(), input.descrizione(), input.colore(),
                input.materiale(), input.immagine(), input.prezzo(), idProdotto);
        if (aggiornate == 0) return false;
        inserisciSottotipo(idProdotto, input);
        aggiornaVarianti(idProdotto, input.varianti());
        return true;
    }

    @Override
    public boolean disattiva(long idProdotto) {
        int aggiornate = jdbc.update("UPDATE dbo.Prodotto SET Attivo = 0 WHERE IdProdotto = ?", idProdotto);
        if (aggiornate == 0) return false;
        jdbc.update("UPDATE dbo.VarianteProdotto SET Attiva = 0 WHERE IdProdotto = ?", idProdotto);
        return true;
    }

    private void salvaSottotipo(long idProdotto, ProdottoInput input) {
        rimuoviSottotipi(idProdotto);
        inserisciSottotipo(idProdotto, input);
    }

    private void rimuoviSottotipi(long idProdotto) {
        jdbc.update("DELETE FROM dbo.Abito WHERE IdProdotto = ?", idProdotto);
        jdbc.update("DELETE FROM dbo.Accessorio WHERE IdProdotto = ?", idProdotto);
    }

    private void inserisciSottotipo(long idProdotto, ProdottoInput input) {
        if (input.tipo() == TipoProdotto.ABITO) {
            jdbc.update("INSERT INTO dbo.Abito (IdProdotto, Designer, Stile) VALUES (?, ?, ?)",
                    idProdotto, input.designer().trim(), input.stile().trim());
        } else {
            jdbc.update("INSERT INTO dbo.Accessorio (IdProdotto) VALUES (?)", idProdotto);
        }
    }

    private void aggiornaVarianti(long idProdotto, List<ProdottoInput.VarianteInput> varianti) {
        List<String> taglie = new ArrayList<>();
        for (ProdottoInput.VarianteInput variante : varianti) {
            taglie.add(variante.taglia().name());
            Long idVariante = trovaVariante(idProdotto, variante.taglia().name());
            if (idVariante == null) inserisciVariante(idProdotto, variante);
            else jdbc.update("UPDATE dbo.VarianteProdotto SET QuantitaDisponibile = ?, Attiva = 1 WHERE IdVariante = ?",
                    variante.quantitaDisponibile(), idVariante);
        }
        if (taglie.isEmpty()) {
            jdbc.update("UPDATE dbo.VarianteProdotto SET Attiva = 0 WHERE IdProdotto = ?", idProdotto);
            return;
        }
        String placeholders = String.join(",", taglie.stream().map(ignored -> "?").toList());
        List<Object> parametri = new ArrayList<>();
        parametri.add(idProdotto);
        parametri.addAll(taglie);
        jdbc.update("UPDATE dbo.VarianteProdotto SET Attiva = 0 WHERE IdProdotto = ? AND Taglia NOT IN ("
                + placeholders + ")", parametri.toArray());
    }

    private Long trovaVariante(long idProdotto, String taglia) {
        List<Long> id = jdbc.query("""
                SELECT IdVariante FROM dbo.VarianteProdotto WITH (UPDLOCK, HOLDLOCK)
                WHERE IdProdotto = ? AND Taglia = ?
                """, (rs, row) -> rs.getLong(1), idProdotto, taglia);
        return id.isEmpty() ? null : id.getFirst();
    }

    private void inserisciVariante(long idProdotto, ProdottoInput.VarianteInput variante) {
        jdbc.update("""
                INSERT INTO dbo.VarianteProdotto (IdProdotto, Taglia, QuantitaDisponibile, Attiva)
                VALUES (?, ?, ?, 1)
                """, idProdotto, variante.taglia().name(), variante.quantitaDisponibile());
    }
}
