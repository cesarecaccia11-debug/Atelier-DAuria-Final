package it.atelierdauria.vendita;

import it.atelierdauria.catalogo.Taglia;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record Ordine(String idOrdine, String cliente, Instant dataOrdine, BigDecimal importo, StatoOrdine stato) {
    public record Riga(String prodotto, Taglia taglia, int quantita, BigDecimal prezzoAcquisto) {}
    public record Dettaglio(Ordine ordine, Consegna consegna, List<Riga> righe) {}
}
