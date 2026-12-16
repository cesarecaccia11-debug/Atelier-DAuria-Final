package it.atelierdauria.vendita.service;

import it.atelierdauria.utenti.service.Autenticazione.Identita;
import it.atelierdauria.utenti.service.Autenticazione.Ruolo;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import static org.springframework.http.HttpStatus.*;

@Component
public class AccessoVendite {
    private Identita verifica(Ruolo ruolo) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof Identita id))
            throw new ProblemaVendita(UNAUTHORIZED, "Accedi per continuare.");
        if (id.ruolo() != ruolo)
            throw new ProblemaVendita(FORBIDDEN, "Operazione non consentita per questo account.");
        return id;
    }
    public long cliente() { return Long.parseLong(verifica(Ruolo.CLIENTE).identificativo()); }
    public void amministratore() { verifica(Ruolo.AMMINISTRATORE); }
}
