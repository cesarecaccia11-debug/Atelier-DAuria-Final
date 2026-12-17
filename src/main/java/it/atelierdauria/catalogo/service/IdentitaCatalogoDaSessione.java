package it.atelierdauria.catalogo.service;

import it.atelierdauria.utenti.service.Autenticazione;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Legge esclusivamente l'identità server-side lasciata nella sessione dal login.
 * La chiave deriva dal contratto condiviso; non viene mai letta da parametri o header del client.
 */
@Component
public class IdentitaCatalogoDaSessione implements CatalogoIdentitaCorrente {
    public static final String ATTRIBUTO_IDENTITA = Autenticazione.Identita.class.getName();

    private final HttpServletRequest richiesta;

    public IdentitaCatalogoDaSessione(HttpServletRequest richiesta) {
        this.richiesta = richiesta;
    }

    @Override
    public Optional<Autenticazione.Identita> identita() {
        HttpSession sessione = richiesta.getSession(false);
        if (sessione == null) {
            return Optional.empty();
        }
        Object valore = sessione.getAttribute(ATTRIBUTO_IDENTITA);
        return valore instanceof Autenticazione.Identita identita
                ? Optional.of(identita)
                : Optional.empty();
    }
}
