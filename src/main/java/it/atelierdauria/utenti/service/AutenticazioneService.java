package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.CharBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Optional;

/** Implementazione condivisa del contratto usato dagli altri sottosistemi. */
@Service
public class AutenticazioneService implements Autenticazione {
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private final UtenteRegistratoDao utentiDao;
    private final PasswordEncoder passwordEncoder;
    private final String hashEsistenteFittizio;

    public AutenticazioneService(UtenteRegistratoDao utentiDao, PasswordEncoder passwordEncoder) {
        this.utentiDao = utentiDao;
        this.passwordEncoder = passwordEncoder;
        this.hashEsistenteFittizio = creaHashFittizio(passwordEncoder);
    }

    @Override
    public Optional<Identita> autentica(String email, char[] password) {
        try {
            if (email == null || email.isBlank() || password == null || password.length == 0) {
                return Optional.empty();
            }
            Optional<CredenzialeAccount> account = utentiDao.trovaCredenziale(email.trim());
            String hash = account.map(CredenzialeAccount::passwordHash).orElse(hashEsistenteFittizio);
            boolean passwordValida = passwordEncoder.matches(CharBuffer.wrap(password), hash);
            if (account.isEmpty() || !account.get().attivo() || !passwordValida) {
                return Optional.empty();
            }
            CredenzialeAccount credenziale = account.get();
            return Optional.of(new Identita(credenziale.identificativo(), credenziale.ruolo()));
        } finally {
            if (password != null) {
                Arrays.fill(password, '\0');
            }
        }
    }

    private static String creaHashFittizio(PasswordEncoder encoder) {
        byte[] random = new byte[32];
        char[] password = new char[random.length * 2];
        new SecureRandom().nextBytes(random);
        for (int i = 0; i < random.length; i++) {
            int valore = random[i] & 0xff;
            password[i * 2] = HEX[valore >>> 4];
            password[i * 2 + 1] = HEX[valore & 0x0f];
        }
        try {
            return encoder.encode(CharBuffer.wrap(password));
        } finally {
            Arrays.fill(random, (byte) 0);
            Arrays.fill(password, '\0');
        }
    }
}
