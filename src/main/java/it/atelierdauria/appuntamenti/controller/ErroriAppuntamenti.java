package it.atelierdauria.appuntamenti.controller;

import it.atelierdauria.appuntamenti.service.ErroreAppuntamento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestControllerAdvice(assignableTypes = AppuntamentiController.class)
class ErroriAppuntamenti {
    private static final Logger LOG = LoggerFactory.getLogger(ErroriAppuntamenti.class);

    @ExceptionHandler(ErroreAppuntamento.class)
    ResponseEntity<Errori> dominio(ErroreAppuntamento errore) {
        HttpStatus stato = switch (errore.codice()) {
            case FASCIA_OCCUPATA, STATO_NON_MODIFICABILE -> HttpStatus.CONFLICT;
            case NON_TROVATO -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.BAD_REQUEST;
        };
        return risposta(stato, errore.codice().name(), errore.getMessage());
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Errori> richiesta(ResponseStatusException errore) {
        return risposta(errore.getStatusCode(), "RICHIESTA_NON_VALIDA", errore.getReason());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<Errori> formato() {
        return risposta(HttpStatus.BAD_REQUEST, "RICHIESTA_NON_VALIDA", "Controlla i dati inseriti.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Errori> accessoNegato() {
        return risposta(HttpStatus.FORBIDDEN, "ACCESSO_NEGATO", "Non puoi eseguire questa operazione.");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ResponseEntity<Errori> persistenza(RuntimeException errore) {
        LOG.warn("Operazione appuntamenti non completata ({})", errore.getClass().getSimpleName());
        return risposta(HttpStatus.SERVICE_UNAVAILABLE, "AGENDA_NON_ACCESSIBILE",
                "Impossibile completare l’operazione. Controlla l’agenda prima di riprovare.");
    }

    private static ResponseEntity<Errori> risposta(HttpStatusCode stato, String codice, String dettaglio) {
        return ResponseEntity.status(stato).contentType(MediaType.valueOf(AppuntamentiController.JSON_API))
                .body(new Errori(List.of(new Errore(Integer.toString(stato.value()), codice, dettaglio))));
    }

    record Errori(List<Errore> errors) {}
    record Errore(String status, String code, String detail) {}
}
