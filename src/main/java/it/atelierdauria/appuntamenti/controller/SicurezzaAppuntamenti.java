package it.atelierdauria.appuntamenti.controller;

import it.atelierdauria.utenti.service.Autenticazione;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.util.Arrays;
import java.util.List;

@Configuration(proxyBeanMethods = false)
class SicurezzaAppuntamenti {
    @Bean
    @Order(10)
    SecurityFilterChain appuntamentiSecurity(HttpSecurity http,
            @Qualifier("autenticazioneAppuntamenti") AuthenticationProvider provider) throws Exception {
        return http
                .securityMatcher("/appuntamenti", "/appuntamenti/**")
                .authenticationManager(new ProviderManager(provider))
                .authorizeHttpRequests(regole -> regole
                        .requestMatchers("/appuntamenti/login.html", "/appuntamenti/atelier.css",
                                "/appuntamenti/login.js", "/appuntamenti/api/csrf").permitAll()
                        .requestMatchers("/appuntamenti/api/agenda/**").hasRole("AMMINISTRATORE")
                        .requestMatchers("/appuntamenti/api/prenotazioni/**").hasRole("CLIENTE")
                        .anyRequest().hasAnyRole("CLIENTE", "AMMINISTRATORE"))
                .exceptionHandling(errori -> errori.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/appuntamenti/api/**")))
                .formLogin(login -> login.loginPage("/appuntamenti/login.html")
                        .loginProcessingUrl("/appuntamenti/login")
                        .defaultSuccessUrl("/appuntamenti/index.html", true).permitAll())
                .logout(logout -> logout.logoutUrl("/appuntamenti/logout")
                        .logoutSuccessUrl("/appuntamenti/login.html"))
                .headers(headers -> headers.contentSecurityPolicy(policy -> policy.policyDirectives(
                        "default-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'")))
                .build();
    }

    /**
     * La presenza di questo bean evita l'utente di sviluppo generato da Spring Boot.
     * Il provider effettivo viene risolto a ogni login.
     */
    @Bean
    AuthenticationProvider autenticazioneAppuntamenti(ObjectProvider<Autenticazione> autenticazione) {
        return new ProviderAppuntamenti(autenticazione);
    }

    private record ProviderAppuntamenti(ObjectProvider<Autenticazione> autenticazione)
            implements AuthenticationProvider {
        @Override
        public Authentication authenticate(Authentication richiesta) {
            Autenticazione servizio = autenticazione.getIfUnique();
            if (servizio == null) {
                throw new AuthenticationServiceException("Accesso utenti al momento non disponibile.");
            }
            String email = richiesta.getName().strip();
            if (email.isBlank() || email.length() > 255
                    || !(richiesta.getCredentials() instanceof String valorePassword) || valorePassword.isEmpty()) {
                throw new BadCredentialsException("Credenziali non valide.");
            }
            char[] password = valorePassword.toCharArray();
            try {
                Autenticazione.Identita identita = servizio.autentica(email, password)
                        .filter(risultato -> risultato.ruolo() != null && risultato.identificativo() != null
                                && !risultato.identificativo().isBlank())
                        .orElseThrow(() -> new BadCredentialsException("Credenziali non valide."));
                return UsernamePasswordAuthenticationToken.authenticated(identita, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + identita.ruolo().name())));
            } catch (DataAccessException e) {
                throw new AuthenticationServiceException("Accesso utenti al momento non disponibile.");
            } finally {
                Arrays.fill(password, '\0');
            }
        }

        @Override
        public boolean supports(Class<?> tipo) {
            return UsernamePasswordAuthenticationToken.class.isAssignableFrom(tipo);
        }
    }
}
