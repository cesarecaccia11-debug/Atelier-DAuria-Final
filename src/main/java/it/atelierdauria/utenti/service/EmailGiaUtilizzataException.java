package it.atelierdauria.utenti.service;

public class EmailGiaUtilizzataException extends ErroreUtenti {
    public EmailGiaUtilizzataException() {
        super("L'indirizzo email è già associato a un account.");
    }
}
