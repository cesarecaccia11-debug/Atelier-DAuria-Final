package it.atelierdauria.utenti.service;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class IdentitaAuthenticationProvider implements AuthenticationProvider {
    private final Autenticazione autenticazione;

    public IdentitaAuthenticationProvider(Autenticazione autenticazione) {
        this.autenticazione = autenticazione;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        if (!(authentication.getCredentials() instanceof char[] password)) {
            throw new BadCredentialsException("Credenziali non valide.");
        }
        String email = authentication.getName();
        Autenticazione.Identita identita = autenticazione.autentica(email, password)
                .orElseThrow(() -> new BadCredentialsException("Email o password non corrette."));
        return UsernamePasswordAuthenticationToken.authenticated(identita, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + identita.ruolo().name())));
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
