package it.atelierdauria.appuntamenti.service;

record ModificaAppuntamento(long id, Tipo tipo) {
    enum Tipo {
        PRENOTATO,
        SPOSTATO
    }
}
