package it.atelierdauria.catalogo;

import java.util.regex.Pattern;

/** Identificativi testuali trasportabili nei percorsi HTTP del catalogo e del carrello. */
public final class IdentificativoCatalogo {
    private static final Pattern FORMATO = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._~-]{0,254}");

    private IdentificativoCatalogo() {}

    public static boolean valido(String valore) {
        return valore != null && FORMATO.matcher(valore).matches();
    }
}
