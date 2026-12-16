package it.atelierdauria.utenti.controller;

import java.time.LocalDate;

public record ProfiloAttributes(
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
