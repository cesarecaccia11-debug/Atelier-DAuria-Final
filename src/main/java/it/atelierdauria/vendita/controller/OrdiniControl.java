package it.atelierdauria.vendita.controller;

import it.atelierdauria.vendita.Ordine;
import it.atelierdauria.vendita.service.OrdiniService;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/vendite")
public class OrdiniControl {
    private final OrdiniService service;
    public OrdiniControl(OrdiniService service) { this.service = service; }
    @GetMapping("/ordini")
    public List<Ordine> storico() { return service.storico(); }
    @GetMapping("/ordini/{ordine}")
    public Ordine.Dettaglio ordine(@PathVariable long ordine) { return service.dettaglioCliente(ordine); }
    @GetMapping("/admin/ordini")
    public List<Ordine> ricevuti() { return service.ricevuti(); }
    @GetMapping("/admin/ordini/{ordine}")
    public Ordine.Dettaglio dettaglio(@PathVariable long ordine) { return service.dettaglioAmministrativo(ordine); }
}
