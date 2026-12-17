package it.atelierdauria.appuntamenti.service;

public class ErroreAppuntamento extends RuntimeException {
    public enum Codice {
        SEDE_NON_VALIDA, DATA_NON_DISPONIBILE, ORARIO_NON_VALIDO, NOTA_NON_VALIDA,
        FASCIA_OCCUPATA, NON_TROVATO, STATO_NON_MODIFICABILE
    }

    private final Codice codice;

    ErroreAppuntamento(Codice codice, String messaggio) {
        super(messaggio);
        this.codice = codice;
    }

    public Codice codice() {
        return codice;
    }
}
