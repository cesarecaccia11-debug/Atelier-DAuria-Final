package it.atelierdauria.utenti.service;

import java.time.LocalDate;

public record DatiAggiornamentoProfilo(
        String email,
        String nome,
        String cognome,
        String prefissoTelefonico,
        String telefono,
        String indirizzo,
        LocalDate dataDiNascita,
        char[] passwordCorrente,
        char[] nuovaPassword,
        char[] confermaNuovaPassword) {
}
