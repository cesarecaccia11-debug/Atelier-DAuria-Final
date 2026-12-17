package it.atelierdauria.catalogo.controller;

import it.atelierdauria.catalogo.CatalogoException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Restituisce gli errori di validazione e autorizzazione in formato JSON uniforme. */
@RestControllerAdvice
public class CatalogoErrorHandler {
    @ExceptionHandler(CatalogoException.class)
    public ResponseEntity<ErroreApi> catalogo(CatalogoException errore) {
        return ResponseEntity.status(errore.status()).body(new ErroreApi(errore.getMessage()));
    }

    public record ErroreApi(String messaggio) {}
}
