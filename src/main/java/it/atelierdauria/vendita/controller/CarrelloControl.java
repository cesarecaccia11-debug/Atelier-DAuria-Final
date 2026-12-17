package it.atelierdauria.vendita.controller;

import it.atelierdauria.vendita.Carrello;
import it.atelierdauria.vendita.service.CarrelloService;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/vendite")
public class CarrelloControl {
    private final CarrelloService service;
    public CarrelloControl(CarrelloService service) { this.service = service; }
    @GetMapping("/carrello")
    public Carrello carrello() { return service.carrello(); }
    @GetMapping("/varianti")
    public List<Carrello.Variante> varianti() { return service.varianti(); }
    @PostMapping("/carrello/{variante}")
    public void aggiungi(@PathVariable String variante, @RequestParam int quantita) {
        service.imposta(variante,quantita,true);
    }
    @PutMapping("/carrello/{variante}")
    public void modifica(@PathVariable String variante, @RequestParam int quantita) {
        service.imposta(variante,quantita,false);
    }
    @DeleteMapping("/carrello/{variante}")
    public void rimuovi(@PathVariable String variante) { service.rimuovi(variante); }
}
