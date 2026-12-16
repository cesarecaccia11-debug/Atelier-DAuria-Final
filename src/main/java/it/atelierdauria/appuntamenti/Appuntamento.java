package it.atelierdauria.appuntamenti;

import java.time.LocalDateTime;

public record Appuntamento(long id, long idCliente, String sede, LocalDateTime dataOra,
                           String nota, StatoAppuntamento stato) {}
