package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Invalida le sessioni se l'identità associata non è più attiva nel database. */
public class AccountAttivoFilter extends OncePerRequestFilter {
    private final UtenteRegistratoDao utentiDao;

    public AccountAttivoFilter(UtenteRegistratoDao utentiDao) {
        this.utentiDao = utentiDao;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                && authentication.getPrincipal() instanceof Autenticazione.Identita identita
                && !utentiDao.identitaAttiva(identita.identificativo(), identita.ruolo())) {
            new SecurityContextLogoutHandler().logout(request, response, authentication);
            SecurityContextHolder.clearContext();
        }
        chain.doFilter(request, response);
    }
}
