package it.atelierdauria.utenti.service;

public class ErroreUtenti extends RuntimeException {
    public ErroreUtenti(String message) {
        super(message);
    }

    public ErroreUtenti(String message, Throwable cause) {
        super(message, cause);
    }
}
