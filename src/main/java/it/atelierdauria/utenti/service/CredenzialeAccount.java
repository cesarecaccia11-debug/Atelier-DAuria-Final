package it.atelierdauria.utenti.service;

/** Credenziali interne, mai serializzate nelle risposte HTTP. */
public record CredenzialeAccount(String identificativo, String passwordHash, Autenticazione.Ruolo ruolo, boolean attivo) {
}
