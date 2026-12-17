package it.atelierdauria.vendita.controller;

import it.atelierdauria.vendita.service.ProblemaVendita;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(basePackageClasses = CarrelloControl.class)
public class ErroriVendite {
    public record Errore(String messaggio) {}
    @ExceptionHandler(ProblemaVendita.class)
    public ResponseEntity<Errore> problema(ProblemaVendita ex) {
        return ResponseEntity.status(ex.stato()).body(new Errore(ex.getMessage()));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Errore> database() {
        return ResponseEntity.status(503).body(new Errore("Servizio dati temporaneamente indisponibile."));
    }
}
