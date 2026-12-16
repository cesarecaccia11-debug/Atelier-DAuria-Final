package it.atelierdauria.utenti.service;

import java.time.LocalDate;

/** Dati del profilo che possono essere restituiti al cliente. */
public record ProfiloCliente(
        String idCliente,
        String email,
        String nome,
        String cognome,
        LocalDate dataDiNascita,
        String indirizzo,
        String prefissoTelefonico,
        String telefono) {
}
