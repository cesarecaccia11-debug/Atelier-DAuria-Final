package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionOperations;

import java.nio.CharBuffer;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

/** Flusso invocato solo dal comando interattivo di manutenzione. */
public class ProvisioningAmministratore {
    private static final Pattern CODICE_FISCALE = Pattern.compile("[A-Z0-9]{16}");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+");

    private final UtenteRegistratoDao dao;
    private final PasswordEncoder encoder;
    private final TransactionOperations transazioni;

    public ProvisioningAmministratore(UtenteRegistratoDao dao, PasswordEncoder encoder,
                                     TransactionOperations transazioni) {
        this.dao = dao;
        this.encoder = encoder;
        this.transazioni = transazioni;
    }

    public boolean creaPrimo(String cf, String nome, String cognome, String email,
                             char[] password, char[] conferma) {
        try {
            String codice = testo(cf, 16).toUpperCase(Locale.ROOT);
            String nomeValido = testo(nome, 100);
            String cognomeValido = testo(cognome, 100);
            String indirizzo = testo(email, 255);
            if (!CODICE_FISCALE.matcher(codice).matches() || !EMAIL.matcher(indirizzo).matches()
                    || password == null || password.length < 16 || !Arrays.equals(password, conferma)) {
                throw new IllegalArgumentException("Dati non validi o password e conferma diverse.");
            }
            String hash = encoder.encode(CharBuffer.wrap(password));
            return Boolean.TRUE.equals(transazioni.execute(stato ->
                    dao.creaPrimoAmministratore(codice, nomeValido, cognomeValido, indirizzo, hash) == 1));
        } finally {
            if (password != null) Arrays.fill(password, '\0');
            if (conferma != null) Arrays.fill(conferma, '\0');
        }
    }

    private static String testo(String valore, int limite) {
        if (valore == null || valore.isBlank() || valore.strip().length() > limite) {
            throw new IllegalArgumentException("Uno dei campi obbligatori è vuoto o troppo lungo.");
        }
        return valore.strip();
    }
}
