package it.atelierdauria.catalogo.dao;

import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.ProdottoInput;
import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.catalogo.TipoProdotto;
import it.atelierdauria.catalogo.VarianteCatalogo;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** DAO basato sulle colonne e sui vincoli reali di database/01_schema.sql. */
@Repository
public class JdbcCatalogoDao implements CatalogoDao {
    private static final String PRODOTTO_SELECT = """
            SELECT p.IdProdotto, p.Tipo, p.Nome, p.Descrizione, p.Colore, p.Materiale,
                   p.img, p.Prezzo, p.Attivo, a.Designer, a.Stile, ac.Tipo AS TipoAccessorio, g.QuantitaTotale
            FROM dbo.Prodotto p
            LEFT JOIN dbo.Abito a ON a.IdProdotto = p.IdProdotto
            LEFT JOIN dbo.Accessorio ac ON ac.IdProdotto = p.IdProdotto
            JOIN dbo.GiacenzaProdotto g ON g.IdProdotto = p.IdProdotto
            """;

    private static final RowMapper<ProdottoCatalogo> PRODOTTO_MAPPER = (rs, row) -> new ProdottoCatalogo(
            rs.getString("IdProdotto"), TipoProdotto.valueOf(rs.getString("Tipo")), rs.getString("Nome"),
            rs.getString("Descrizione"), rs.getString("Colore"), rs.getString("Materiale"),
            rs.getString("img"), rs.getBigDecimal("Prezzo"), rs.getBoolean("Attivo"),
            rs.getString("Designer"), rs.getString("Stile"), rs.getString("TipoAccessorio"),
            List.of(), rs.getLong("QuantitaTotale"));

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
                       OR COALESCE(a.Designer, N'') LIKE ? OR COALESCE(a.Stile, N'') LIKE ?
                       OR COALESCE(ac.Tipo, N'') LIKE ?)
                ORDER BY p.Nome, p.IdProdotto
                """, PRODOTTO_MAPPER,
                includiDisattivi ? 1 : 0, termine, like, like, like, like, like, like, like);
    }

    @Override
    public Optional<ProdottoCatalogo> dettagli(String idProdotto, boolean includiDisattivi) {
        List<ProdottoCatalogo> risultati = jdbc.query(PRODOTTO_SELECT + """
                WHERE p.IdProdotto = ? AND (? = 1 OR p.Attivo = 1)
                """, PRODOTTO_MAPPER, idProdotto, includiDisattivi ? 1 : 0);
        if (risultati.isEmpty()) return Optional.empty();
        ProdottoCatalogo prodotto = risultati.getFirst();
        List<VarianteCatalogo> varianti = jdbc.query("""
                SELECT IdVariante, Taglia, [QuantitàDisp], Attiva
                FROM dbo.VarianteProdotto
                WHERE IdProdotto = ? AND (? = 1 OR Attiva = 1)
                ORDER BY CASE Taglia WHEN N'XS' THEN 1 WHEN N'S' THEN 2 WHEN N'M' THEN 3
                         WHEN N'L' THEN 4 WHEN N'XL' THEN 5 WHEN N'XXL' THEN 6 ELSE 7 END
                """, (rs, row) -> new VarianteCatalogo(rs.getString("IdVariante"),
                Taglia.valueOf(rs.getString("Taglia")), rs.getInt("QuantitàDisp"), rs.getBoolean("Attiva")),
                idProdotto, includiDisattivi ? 1 : 0);
        return Optional.of(new ProdottoCatalogo(prodotto.idProdotto(), prodotto.tipo(), prodotto.nome(),
                prodotto.descrizione(), prodotto.colore(), prodotto.materiale(), prodotto.immagine(),
                prodotto.prezzo(), prodotto.attivo(), prodotto.designer(), prodotto.stile(), prodotto.tipoAccessorio(), varianti,
                prodotto.quantitaTotale()));
    }

    @Override
    public String inserisci(ProdottoInput input) {
        String idProdotto = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO dbo.Prodotto (IdProdotto, Tipo, Nome, Descrizione, Colore, Materiale, img, Prezzo)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, idProdotto, input.tipo().name(), input.nome().trim(), input.descrizione(), input.colore(),
                input.materiale(), input.immagine(), input.prezzo());
        inserisciSottotipo(idProdotto, input);
        for (ProdottoInput.VarianteInput variante : input.varianti()) inserisciVariante(idProdotto, variante);
        return idProdotto;
    }

    @Override
    public boolean modifica(String idProdotto, ProdottoInput input) {
        List<Integer> esistente = jdbc.query("""
                SELECT 1 FROM dbo.Prodotto WITH (UPDLOCK, HOLDLOCK) WHERE IdProdotto = ?
                """, (rs, row) -> rs.getInt(1), idProdotto);
        if (esistente.isEmpty()) return false;
        rimuoviSottotipi(idProdotto);
        int aggiornate = jdbc.update("""
                UPDATE dbo.Prodotto
                SET Tipo = ?, Nome = ?, Descrizione = ?, Colore = ?, Materiale = ?, img = ?, Prezzo = ?, Attivo = 1
                WHERE IdProdotto = ?
                """, input.tipo().name(), input.nome().trim(), input.descrizione(), input.colore(),
                input.materiale(), input.immagine(), input.prezzo(), idProdotto);
        if (aggiornate == 0) return false;
        inserisciSottotipo(idProdotto, input);
        aggiornaVarianti(idProdotto, input.varianti());
        return true;
    }

    @Override
    public boolean disattiva(String idProdotto) {
        int aggiornate = jdbc.update("UPDATE dbo.Prodotto SET Attivo = 0 WHERE IdProdotto = ?", idProdotto);
        if (aggiornate == 0) return false;
        jdbc.update("UPDATE dbo.VarianteProdotto SET Attiva = 0 WHERE IdProdotto = ?", idProdotto);
        return true;
    }

    private void rimuoviSottotipi(String idProdotto) {
        jdbc.update("DELETE FROM dbo.Abito WHERE IdProdotto = ?", idProdotto);
        jdbc.update("DELETE FROM dbo.Accessorio WHERE IdProdotto = ?", idProdotto);
    }

    private void inserisciSottotipo(String idProdotto, ProdottoInput input) {
        if (input.tipo() == TipoProdotto.ABITO) {
            jdbc.update("INSERT INTO dbo.Abito (IdProdotto, Designer, Stile) VALUES (?, ?, ?)",
                    idProdotto, input.designer().trim(), input.stile().trim());
        } else {
            jdbc.update("INSERT INTO dbo.Accessorio (IdProdotto, Tipo) VALUES (?, ?)",
                    idProdotto, input.tipoAccessorio().trim());
        }
    }

    private void aggiornaVarianti(String idProdotto, List<ProdottoInput.VarianteInput> varianti) {
        List<String> taglie = new ArrayList<>();
        for (ProdottoInput.VarianteInput variante : varianti) {
            taglie.add(variante.taglia().name());
            String idVariante = trovaVariante(idProdotto, variante.taglia().name());
            if (idVariante == null) inserisciVariante(idProdotto, variante);
            else jdbc.update("UPDATE dbo.VarianteProdotto SET [QuantitàDisp] = ?, Attiva = 1 WHERE IdVariante = ?",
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

    private String trovaVariante(String idProdotto, String taglia) {
        List<String> id = jdbc.query("""
                SELECT IdVariante FROM dbo.VarianteProdotto WITH (UPDLOCK, HOLDLOCK)
                WHERE IdProdotto = ? AND Taglia = ?
                """, (rs, row) -> rs.getString(1), idProdotto, taglia);
        return id.isEmpty() ? null : id.getFirst();
    }

    private void inserisciVariante(String idProdotto, ProdottoInput.VarianteInput variante) {
        jdbc.update("""
                INSERT INTO dbo.VarianteProdotto (IdVariante, IdProdotto, Taglia, [QuantitàDisp], Attiva)
                VALUES (?, ?, ?, ?, 1)
                """, UUID.randomUUID().toString(), idProdotto, variante.taglia().name(), variante.quantitaDisponibile());
    }
}
