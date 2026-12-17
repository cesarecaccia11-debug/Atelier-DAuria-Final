package it.atelierdauria.vendita;

import com.fasterxml.jackson.annotation.JsonFormat;
import it.atelierdauria.catalogo.Taglia;
import java.math.BigDecimal;
import java.util.List;

public record Carrello(List<Riga> righe, BigDecimal subtotale) {
    public record Variante(@JsonFormat(shape = JsonFormat.Shape.STRING) long idVariante,
                           String prodotto, Taglia taglia, BigDecimal prezzo) {}
    public record Riga(Variante variante, int quantita, BigDecimal importo) {
        public Riga(Variante variante, int quantita) {
            this(variante, quantita, variante.prezzo().multiply(BigDecimal.valueOf(quantita)));
        }
    }
    public static Carrello da(List<Riga> righe) {
        return new Carrello(List.copyOf(righe), righe.stream().map(Riga::importo)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
