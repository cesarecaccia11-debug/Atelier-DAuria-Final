package it.atelierdauria.appuntamenti.controller;

import it.atelierdauria.appuntamenti.Appuntamento;
import it.atelierdauria.appuntamenti.StatoAppuntamento;
import it.atelierdauria.appuntamenti.service.GestioneAppuntamentiService;
import it.atelierdauria.appuntamenti.service.GestioneAppuntamentiService.Disponibilita;
import it.atelierdauria.utenti.service.Autenticazione.Identita;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Controller
@RequestMapping("/appuntamenti")
public class AppuntamentiController {
    static final String JSON_API = "application/vnd.api+json";
    private static final String TIPO = "appuntamenti";
    private final GestioneAppuntamentiService service;

    public AppuntamentiController(GestioneAppuntamentiService service) {
        this.service = service;
    }

    @GetMapping({"", "/"})
    String pagina() {
        return "redirect:/appuntamenti/index.html";
    }

    @GetMapping("/login.html")
    String login() {
        return "redirect:/account.html";
    }

    @GetMapping(value = "/api/csrf", produces = JSON_API)
    @ResponseBody
    Map<String, Map<String, String>> csrf(CsrfToken csrf) {
        return Map.of("meta", Map.of("headerName", csrf.getHeaderName(),
                "parameterName", csrf.getParameterName(), "token", csrf.getToken()));
    }

    @GetMapping(value = "/api/sessione", produces = JSON_API)
    @ResponseBody
    Map<String, Map<String, String>> sessione(@AuthenticationPrincipal Identita identita) {
        return Map.of("meta", Map.of("ruolo", identita.ruolo().name()));
    }

    @GetMapping(value = "/api/sedi", produces = JSON_API)
    @ResponseBody
    Documento<List<Risorsa<Map<String, String>>>> sedi(@AuthenticationPrincipal Identita identita) {
        return new Documento<>(service.sedi(identita).stream()
                .map(nome -> new Risorsa<>("sedi", nome, Map.of("nome", nome))).toList());
    }

    @GetMapping(value = "/api/disponibilita", produces = JSON_API)
    @ResponseBody
    Documento<Risorsa<Disponibilita>> disponibilita(@AuthenticationPrincipal Identita identita,
            @RequestParam(required = false) String sede,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var fasce = service.disponibilita(identita, sede, data);
        return new Documento<>(new Risorsa<>("disponibilita", fasce.sede() + "/" + data, fasce));
    }

    @PostMapping(value = "/api/prenotazioni", consumes = JSON_API, produces = JSON_API)
    ResponseEntity<Documento<Risorsa<Dettaglio>>> prenota(@AuthenticationPrincipal Identita identita,
            @RequestBody Documento<Risorsa<NuovaPrenotazione>> richiesta) {
        NuovaPrenotazione dati = attributi(richiesta, null);
        Appuntamento appuntamento = service.prenota(identita, dati.sede(), dati.data(), dati.ora(), dati.nota());
        var posizione = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .pathSegment(Long.toString(appuntamento.id())).build().toUri();
        return ResponseEntity.created(posizione).body(new Documento<>(dettaglio(appuntamento)));
    }

    @GetMapping(value = "/api/prenotazioni", produces = JSON_API)
    @ResponseBody
    Documento<List<Risorsa<Dettaglio>>> miei(@AuthenticationPrincipal Identita identita) {
        return new Documento<>(service.miei(identita).stream().map(AppuntamentiController::dettaglio).toList());
    }

    @GetMapping(value = "/api/prenotazioni/{id}", produces = JSON_API)
    @ResponseBody
    Documento<Risorsa<Dettaglio>> mio(@AuthenticationPrincipal Identita identita, @PathVariable long id) {
        return new Documento<>(dettaglio(service.mio(identita, id)));
    }

    @PatchMapping(value = "/api/prenotazioni/{id}", consumes = JSON_API, produces = JSON_API)
    @ResponseBody
    Documento<Risorsa<Dettaglio>> annulla(@AuthenticationPrincipal Identita identita, @PathVariable long id,
            @RequestBody Documento<Risorsa<Annullamento>> richiesta) {
        if (attributi(richiesta, Long.toString(id)).stato() != StatoAppuntamento.ANNULLATO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica lo stato ANNULLATO.");
        }
        return new Documento<>(dettaglio(service.annulla(identita, id)));
    }

    @GetMapping(value = "/api/agenda", produces = JSON_API)
    @ResponseBody
    Documento<List<Risorsa<DettaglioAdmin>>> agenda(@AuthenticationPrincipal Identita identita) {
        return new Documento<>(service.tutti(identita).stream().map(AppuntamentiController::dettaglioAdmin).toList());
    }

    @GetMapping(value = "/api/agenda/{id}", produces = JSON_API)
    @ResponseBody
    Documento<Risorsa<DettaglioAdmin>> agenda(@AuthenticationPrincipal Identita identita, @PathVariable long id) {
        return new Documento<>(dettaglioAdmin(service.dettaglioAdmin(identita, id)));
    }

    @PatchMapping(value = "/api/agenda/{id}", consumes = JSON_API, produces = JSON_API)
    @ResponseBody
    Documento<Risorsa<DettaglioAdmin>> sposta(@AuthenticationPrincipal Identita identita, @PathVariable long id,
            @RequestBody Documento<Risorsa<Spostamento>> richiesta) {
        Spostamento dati = attributi(richiesta, Long.toString(id));
        if (dati.data() == null && dati.ora() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica una nuova data o un nuovo orario.");
        }
        return new Documento<>(dettaglioAdmin(service.sposta(identita, id, dati.data(), dati.ora())));
    }

    private static <T> T attributi(Documento<Risorsa<T>> richiesta, String id) {
        if (richiesta == null || richiesta.data() == null || richiesta.data().attributes() == null
                || richiesta.data().type() == null || (id != null && richiesta.data().id() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Compila i dati dell’appuntamento.");
        }
        if (!TIPO.equals(richiesta.data().type()) || !Objects.equals(id, richiesta.data().id())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tipo o identificativo non corrispondente.");
        }
        return richiesta.data().attributes();
    }

    private static Risorsa<Dettaglio> dettaglio(Appuntamento appuntamento) {
        return new Risorsa<>(TIPO, Long.toString(appuntamento.id()), new Dettaglio(
                appuntamento.sede(), appuntamento.dataOra(), appuntamento.nota(), appuntamento.stato()));
    }

    private static Risorsa<DettaglioAdmin> dettaglioAdmin(Appuntamento appuntamento) {
        return new Risorsa<>(TIPO, Long.toString(appuntamento.id()), new DettaglioAdmin(
                Long.toString(appuntamento.idCliente()), appuntamento.sede(), appuntamento.dataOra(),
                appuntamento.nota(), appuntamento.stato()));
    }

    record Documento<T>(T data) {}
    record Risorsa<T>(String type, String id, T attributes) {}
    record NuovaPrenotazione(String sede, LocalDate data, LocalTime ora, String nota) {}
    record Annullamento(StatoAppuntamento stato) {}
    record Spostamento(LocalDate data, LocalTime ora) {}
    record Dettaglio(String sede, LocalDateTime dataOra, String nota, StatoAppuntamento stato) {}
    record DettaglioAdmin(String idCliente, String sede, LocalDateTime dataOra, String nota, StatoAppuntamento stato) {}
}
