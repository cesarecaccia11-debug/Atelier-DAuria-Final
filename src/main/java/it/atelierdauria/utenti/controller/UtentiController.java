package it.atelierdauria.utenti.controller;

import it.atelierdauria.utenti.service.Autenticazione;
import it.atelierdauria.utenti.service.DatiAggiornamentoProfilo;
import it.atelierdauria.utenti.service.DatiRegistrazioneCliente;
import it.atelierdauria.utenti.service.ProfiloCliente;
import it.atelierdauria.utenti.service.UtentiService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.Map;

@RestController
@RequestMapping("/api/utenti")
public class UtentiController {
    private static final String JSON_API = "application/vnd.api+json";

    private final UtentiService utentiService;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;

    public UtentiController(UtentiService utentiService, AuthenticationManager authenticationManager,
                            SecurityContextRepository contextRepository,
                            SessionAuthenticationStrategy sessionAuthenticationStrategy) {
        this.utentiService = utentiService;
        this.authenticationManager = authenticationManager;
        this.contextRepository = contextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
    }

    @GetMapping(path = "/csrf", produces = JSON_API)
    public ResponseEntity<JsonApiResponse> csrf(CsrfToken csrfToken) {
        JsonApiResource resource = new JsonApiResource("csrf-tokens", "sessione",
                Map.of("token", csrfToken.getToken()));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(JSON_API))
                .body(JsonApiResponse.data(resource));
    }

    @PostMapping(path = "/registrazione", consumes = JSON_API, produces = JSON_API)
    public ResponseEntity<JsonApiResponse> registra(
            @RequestBody RichiestaJsonApi<RegistrazioneAttributes> richiesta,
            HttpServletRequest request, HttpServletResponse response) {
        RegistrazioneAttributes dati = attributes(richiesta, "registrazioni");
        char[] password = dati.password() == null ? null : dati.password().clone();
        char[] conferma = dati.confermaPassword() == null ? null : dati.confermaPassword().clone();
        try {
            ProfiloCliente profilo = utentiService.registraCliente(new DatiRegistrazioneCliente(
                    dati.email(), dati.nome(), dati.cognome(), dati.prefissoTelefonico(), dati.telefono(),
                    dati.indirizzo(), dati.dataDiNascita(), password, conferma));
            creaSessione(request, response,
                    new Autenticazione.Identita(profilo.idCliente(), Autenticazione.Ruolo.CLIENTE));
            return ResponseEntity.status(HttpStatus.CREATED).contentType(MediaType.parseMediaType(JSON_API))
                    .body(JsonApiResponse.data(profiloResource(profilo)));
        } finally {
            azzera(password);
            azzera(conferma);
            azzera(dati.password());
            azzera(dati.confermaPassword());
        }
    }

    @PostMapping(path = "/login", consumes = JSON_API, produces = JSON_API)
    public ResponseEntity<JsonApiResponse> login(@RequestBody RichiestaJsonApi<LoginAttributes> richiesta,
                                                  HttpServletRequest request, HttpServletResponse response) {
        LoginAttributes dati = attributes(richiesta, "credenziali");
        char[] password = dati.password();
        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(dati.email(), password));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
            contextRepository.saveContext(context, request, response);
            Autenticazione.Identita identita = (Autenticazione.Identita) authentication.getPrincipal();
            JsonApiResource resource = new JsonApiResource("sessioni", "attiva",
                    Map.of("autenticato", true, "ruolo", identita.ruolo().name()));
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(JSON_API))
                    .body(JsonApiResponse.data(resource));
        } catch (BadCredentialsException ex) {
            throw ex;
        } finally {
            azzera(password);
        }
    }

    @PostMapping(path = "/logout", produces = JSON_API)
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response,
                                       Authentication authentication) {
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    @GetMapping(path = "/me", produces = JSON_API)
    public ResponseEntity<JsonApiResponse> profilo(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof Autenticazione.Identita admin
                && admin.ruolo() == Autenticazione.Ruolo.AMMINISTRATORE) {
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(JSON_API))
                    .body(JsonApiResponse.data(new JsonApiResource("sessioni", "attiva",
                            Map.of("autenticato", true, "ruolo", admin.ruolo().name()))));
        }
        Autenticazione.Identita identita = identita(authentication);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(JSON_API))
                .body(JsonApiResponse.data(profiloResource(utentiService.profilo(identita.identificativo()))));
    }

    @PutMapping(path = "/me", consumes = JSON_API, produces = JSON_API)
    public ResponseEntity<JsonApiResponse> aggiornaProfilo(
            @RequestBody RichiestaJsonApi<ProfiloAttributes> richiesta, Authentication authentication) {
        ProfiloAttributes dati = attributes(richiesta, "clienti");
        char[] password = dati.nuovaPassword() == null ? null : dati.nuovaPassword().clone();
        char[] conferma = dati.confermaNuovaPassword() == null ? null : dati.confermaNuovaPassword().clone();
        char[] passwordCorrente = dati.passwordCorrente() == null ? null : dati.passwordCorrente().clone();
        try {
            Autenticazione.Identita identita = identita(authentication);
            ProfiloCliente profilo = utentiService.aggiornaProfilo(identita.identificativo(),
                    new DatiAggiornamentoProfilo(dati.email(), dati.nome(), dati.cognome(),
                            dati.prefissoTelefonico(), dati.telefono(), dati.indirizzo(),
                            dati.dataDiNascita(), passwordCorrente, password, conferma));
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(JSON_API))
                    .body(JsonApiResponse.data(profiloResource(profilo)));
        } finally {
            azzera(password);
            azzera(conferma);
            azzera(passwordCorrente);
            azzera(dati.passwordCorrente());
            azzera(dati.nuovaPassword());
            azzera(dati.confermaNuovaPassword());
        }
    }

    @DeleteMapping(path = "/me", produces = JSON_API)
    public ResponseEntity<Void> disattivaAccount(Authentication authentication,
                                                  HttpServletRequest request, HttpServletResponse response) {
        Autenticazione.Identita identita = identita(authentication);
        utentiService.disattivaAccount(identita.identificativo());
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    private static Autenticazione.Identita identita(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Autenticazione.Identita identita)
                || identita.ruolo() != Autenticazione.Ruolo.CLIENTE) {
            throw new BadCredentialsException("Autenticazione cliente richiesta.");
        }
        return identita;
    }

    private static JsonApiResource profiloResource(ProfiloCliente profilo) {
        return new JsonApiResource("clienti", profilo.idCliente(), Map.of(
                "email", profilo.email(), "nome", profilo.nome(), "cognome", profilo.cognome(),
                "prefissoTelefonico", profilo.prefissoTelefonico(), "telefono", profilo.telefono(),
                "indirizzo", profilo.indirizzo(), "dataDiNascita", profilo.dataDiNascita().toString(),
                "ruolo", Autenticazione.Ruolo.CLIENTE.name()));
    }

    private static <T> T attributes(RichiestaJsonApi<T> richiesta, String tipo) {
        if (richiesta == null || richiesta.data() == null || !tipo.equals(richiesta.data().type())
                || richiesta.data().attributes() == null) {
            throw new it.atelierdauria.utenti.service.DatiNonValidiException(
                    "Il documento JSON:API non contiene gli attributi richiesti.");
        }
        return richiesta.data().attributes();
    }

    private void creaSessione(HttpServletRequest request, HttpServletResponse response,
                              Autenticazione.Identita identita) {
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(identita, null,
                java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "ROLE_" + identita.ruolo().name())));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        // Il cambio di ID protegge anche una sessione anonima precedente.
        HttpSession session = request.getSession(false);
        if (session != null) {
            sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
        }
        contextRepository.saveContext(context, request, response);
    }

    private static void azzera(char[] valore) {
        if (valore != null) {
            Arrays.fill(valore, '\0');
        }
    }
}
