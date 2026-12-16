package it.atelierdauria.catalogo;

import org.springframework.http.HttpStatus;

/** Errore applicativo del catalogo con codice HTTP da restituire al client web. */
public class CatalogoException extends RuntimeException {
    private final HttpStatus status;

    public CatalogoException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    public static CatalogoException richiestaNonValida(String message) {
        return new CatalogoException(HttpStatus.BAD_REQUEST, message);
    }

    public static CatalogoException nonTrovato() {
        return new CatalogoException(HttpStatus.NOT_FOUND, "Prodotto non trovato.");
    }
}
