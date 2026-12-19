package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ContentSecurityPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
public class SicurezzaUtentiConfiguration {
    @Bean
    PasswordEncoder passwordEncoder() {
        return encoderArgon2();
    }

    public static PasswordEncoder encoderArgon2() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    AuthenticationManager authenticationManager(IdentitaAuthenticationProvider provider) {
        return new ProviderManager(provider);
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy() {
        return new ChangeSessionIdAuthenticationStrategy();
    }

    @Bean
    SecurityFilterChain sicurezzaUtenti(HttpSecurity http, UtenteRegistratoDao utentiDao,
                                        SecurityContextRepository contextRepository) throws Exception {
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookiePath("/");
        CsrfTokenRequestAttributeHandler csrfHandler = new CsrfTokenRequestAttributeHandler();
        var percorsi = PathPatternRequestMatcher.withDefaults();
        http
                .csrf(csrf -> csrf.csrfTokenRepository(csrfRepository).csrfTokenRequestHandler(csrfHandler))
                .securityContext(context -> context.securityContextRepository(contextRepository))
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/appuntamenti/login.html", "/appuntamenti/api/csrf",
                                "/api/utenti/registrazione", "/api/utenti/login", "/api/utenti/csrf",
                                "/api/utenti/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/utenti/me").hasAnyRole("CLIENTE", "AMMINISTRATORE")
                        .requestMatchers("/api/utenti/me", "/api/utenti/me/**").hasRole("CLIENTE")
                        .requestMatchers("/admin.html", "/api/admin/**", "/api/vendite/admin/**",
                                "/appuntamenti/api/agenda/**").hasRole("AMMINISTRATORE")
                        .requestMatchers("/appuntamenti/api/prenotazioni/**", "/api/vendite/checkout",
                                "/api/vendite/ordini/**", "/api/vendite/carrello", "/api/vendite/carrello/**",
                                "/api/vendite/varianti").hasRole("CLIENTE")
                        .requestMatchers("/appuntamenti", "/appuntamenti/**").hasAnyRole("CLIENTE", "AMMINISTRATORE")
                        .anyRequest().permitAll())
                .exceptionHandling(errors -> errors
                        .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint("/account.html"),
                                new OrRequestMatcher(percorsi.matcher("/appuntamenti"),
                                        percorsi.matcher("/appuntamenti/"), percorsi.matcher("/appuntamenti/index.html")))
                        .defaultAuthenticationEntryPointFor((request, response, exception) -> scriviErroreApi(
                                request, response, HttpStatus.UNAUTHORIZED, "Autenticazione richiesta"),
                                request -> true)
                        .accessDeniedHandler((request, response, exception) -> scriviErroreApi(
                                request, response, HttpStatus.FORBIDDEN, "Operazione non autorizzata")))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                        percorsi.matcher("/appuntamenti/**"), new ContentSecurityPolicyHeaderWriter(
                                "default-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'"))))
                .addFilterBefore(new AccountAttivoFilter(utentiDao),
                        org.springframework.security.web.access.intercept.AuthorizationFilter.class);
        return http.build();
    }

    private static void scriviErroreApi(HttpServletRequest request, HttpServletResponse response,
                                        HttpStatus status, String dettaglio) throws IOException {
        String percorso = request.getRequestURI().substring(request.getContextPath().length());
        if (!percorso.startsWith("/api/") && !percorso.startsWith("/appuntamenti/api/")) {
            response.sendError(status.value());
            return;
        }
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/vnd.api+json");
        String json = "{\"errors\":[{\"status\":\"" + status.value()
                + "\",\"title\":\"" + dettaglio + "\"}]}";
        response.getWriter().write(json);
    }
}
