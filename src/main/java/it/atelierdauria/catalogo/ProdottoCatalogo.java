package it.atelierdauria.catalogo;

import java.math.BigDecimal;
import java.util.List;

/** Rappresentazione del prodotto usata da catalogo pubblico e gestione amministrativa. */
public record ProdottoCatalogo(
        String idProdotto,
        TipoProdotto tipo,
        String nome,
        String descrizione,
        String colore,
        String materiale,
        String immagine,
        BigDecimal prezzo,
        boolean attivo,
        String designer,
        String stile,
        String tipoAccessorio,
        List<VarianteCatalogo> varianti,
        long quantitaTotale) {

    public ProdottoCatalogo {
        varianti = varianti == null ? List.of() : List.copyOf(varianti);
    }
}
