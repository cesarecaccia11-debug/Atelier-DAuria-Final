package it.atelierdauria.catalogo.service;

import it.atelierdauria.utenti.service.Autenticazione;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Usa il contesto di sicurezza popolato dalla sessione condivisa.
 */
@Component
public class IdentitaCatalogoDaSessione implements CatalogoIdentitaCorrente {
    @Override
    public Optional<Autenticazione.Identita> identita() {
        var autenticazione = SecurityContextHolder.getContext().getAuthentication();
        return autenticazione != null && autenticazione.isAuthenticated()
                && autenticazione.getPrincipal() instanceof Autenticazione.Identita identita
                ? Optional.of(identita)
                : Optional.empty();
    }
}
