package it.atelierdauria.utenti.service;

public class AccountNonTrovatoException extends ErroreUtenti {
    public AccountNonTrovatoException() {
        super("Account non disponibile.");
    }
}
