package it.atelierdauria.catalogo;

import java.math.BigDecimal;
import java.util.List;

/** Dati richiesti per inserire o aggiornare un prodotto. */
public record ProdottoInput(
        TipoProdotto tipo,
        String nome,
        String descrizione,
        String colore,
        String materiale,
        String immagine,
        BigDecimal prezzo,
        String designer,
        String stile,
        String tipoAccessorio,
        List<VarianteInput> varianti) {

    public record VarianteInput(Taglia taglia, Integer quantitaDisponibile) {}
}
