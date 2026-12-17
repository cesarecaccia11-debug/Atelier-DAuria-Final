package it.atelierdauria.vendita.controller;

import it.atelierdauria.vendita.Consegna;
import it.atelierdauria.vendita.service.CheckoutService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/vendite/checkout")
public class InoltraOrdineControl {
    private final CheckoutService service;
    public InoltraOrdineControl(CheckoutService service) { this.service = service; }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutService.Conferma inoltra(@RequestBody Consegna dati) { return service.inoltra(dati); }
}
