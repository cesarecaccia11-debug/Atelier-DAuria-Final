package it.atelierdauria.utenti.controller;

import it.atelierdauria.utenti.service.AccountNonTrovatoException;
import it.atelierdauria.utenti.service.DatiNonValidiException;
import it.atelierdauria.utenti.service.EmailGiaUtilizzataException;
import it.atelierdauria.utenti.service.ErroreUtenti;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.sql.SQLException;

@RestControllerAdvice(basePackageClasses = UtentiController.class)
public class UtentiExceptionHandler {
    private static final MediaType JSON_API = MediaType.parseMediaType("application/vnd.api+json");
    private static final Logger LOG = LoggerFactory.getLogger(UtentiExceptionHandler.class);

    @ExceptionHandler(DatiNonValidiException.class)
    ResponseEntity<JsonApiResponse> datiNonValidi(DatiNonValidiException ex) {
        return errore(HttpStatus.UNPROCESSABLE_ENTITY, "Dati non validi", ex.getMessage());
    }

    @ExceptionHandler(EmailGiaUtilizzataException.class)
    ResponseEntity<JsonApiResponse> emailInUso(EmailGiaUtilizzataException ex) {
        return errore(HttpStatus.CONFLICT, "Email già utilizzata", ex.getMessage());
    }

    @ExceptionHandler(BadCredentialsException.class)
    ResponseEntity<JsonApiResponse> credenzialiErrate() {
        return errore(HttpStatus.UNAUTHORIZED, "Accesso non riuscito", "Email o password non corrette.");
    }

    @ExceptionHandler(AccountNonTrovatoException.class)
    ResponseEntity<JsonApiResponse> accountNonTrovato(AccountNonTrovatoException ex) {
        return errore(HttpStatus.NOT_FOUND, "Account non disponibile", ex.getMessage());
    }

    @ExceptionHandler(ErroreUtenti.class)
    ResponseEntity<JsonApiResponse> erroreApplicativo(ErroreUtenti ex) {
        diagnostica(ex);
        return errore(HttpStatus.SERVICE_UNAVAILABLE, "Operazione non completata", ex.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<JsonApiResponse> richiestaIlleggibile() {
        return errore(HttpStatus.BAD_REQUEST, "Richiesta non valida",
                "Controlla il formato dei dati inviati e riprova.");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<JsonApiResponse> erroreDatabase(DataAccessException ex) {
        diagnostica(ex);
        return errore(HttpStatus.SERVICE_UNAVAILABLE, "Servizio non disponibile",
                "Non è stato possibile accedere ai dati. Riprova più tardi.");
    }

    private static void diagnostica(RuntimeException errore) {
        Throwable causa = errore;
        while (causa.getCause() != null && !(causa instanceof SQLException)) {
            causa = causa.getCause();
        }
        if (causa instanceof SQLException sql) {
            LOG.warn("Persistenza Utenti: SQLState={}, codice={}", sql.getSQLState(), sql.getErrorCode());
        } else {
            LOG.warn("Persistenza Utenti: eccezione={}", causa.getClass().getSimpleName());
        }
    }

    private static ResponseEntity<JsonApiResponse> errore(HttpStatus status, String titolo, String dettaglio) {
        return ResponseEntity.status(status).contentType(JSON_API)
                .body(JsonApiResponse.error(status.value(), titolo, dettaglio));
    }
}
