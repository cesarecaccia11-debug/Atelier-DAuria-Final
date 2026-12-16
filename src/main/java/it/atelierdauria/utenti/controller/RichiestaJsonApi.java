package it.atelierdauria.utenti.controller;

public record RichiestaJsonApi<T>(DatiJsonApi<T> data) {
    public record DatiJsonApi<T>(String type, T attributes) {
    }
}
