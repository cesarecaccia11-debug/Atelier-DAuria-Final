package it.atelierdauria.catalogo.service;

import it.atelierdauria.utenti.service.Autenticazione;

import java.util.Optional;

/** Fornisce l'identità già autenticata dal sottosistema Utenti per la richiesta corrente. */
public interface CatalogoIdentitaCorrente {
    Optional<Autenticazione.Identita> identita();
}
