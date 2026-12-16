package it.atelierdauria.vendita.service;

import org.springframework.http.HttpStatus;

public class ProblemaVendita extends RuntimeException {
    private final HttpStatus stato;
    public ProblemaVendita(HttpStatus stato, String messaggio) {
        super(messaggio);
        this.stato = stato;
    }
    public HttpStatus stato() { return stato; }
}
