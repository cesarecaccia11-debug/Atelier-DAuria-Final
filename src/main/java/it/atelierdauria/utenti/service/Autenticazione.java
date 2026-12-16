package it.atelierdauria.utenti.service;

import java.util.Optional;

/**
 * Punto di accesso condiviso per clienti e amministratori.
 */
public interface Autenticazione {
    /**
     * Restituisce l'identità solo dopo aver verificato le credenziali di un account abilitato.
     * Il chiamante azzera l'array della password dopo l'uso. Le implementazioni non lo conservano.
     */
    Optional<Identita> autentica(String email, char[] password);

    /** Identificativo interno stabile, IdCliente in decimale per il cliente e CF per l'amministratore. */
    record Identita(String identificativo, Ruolo ruolo) {}

    enum Ruolo {
        CLIENTE,
        AMMINISTRATORE
    }
}
