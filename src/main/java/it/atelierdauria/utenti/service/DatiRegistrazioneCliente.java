package it.atelierdauria.utenti.service;

import java.time.LocalDate;

public record DatiRegistrazioneCliente(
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
