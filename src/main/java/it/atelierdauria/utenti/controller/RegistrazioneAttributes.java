package it.atelierdauria.utenti.controller;

import java.time.LocalDate;

public record RegistrazioneAttributes(
        String email,
        String nome,
        String cognome,
        String prefissoTelefonico,
        String telefono,
        String indirizzo,
        LocalDate dataDiNascita,
        char[] password,
        char[] confermaPassword) {
}
