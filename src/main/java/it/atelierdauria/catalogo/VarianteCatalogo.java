package it.atelierdauria.catalogo;

/** Variante di un prodotto con la giacenza autorevole memorizzata a livello variante. */
public record VarianteCatalogo(String idVariante, Taglia taglia, int quantitaDisponibile, boolean attiva) {}
