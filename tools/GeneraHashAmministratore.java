import java.io.Console;
import java.nio.CharBuffer;
import java.util.Arrays;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

/** Genera localmente un hash compatibile con l'autenticazione dell'applicazione. */
class GeneraHashAmministratore {
    public static void main(String[] args) {
        Console console = System.console();
        if (console == null || args.length != 0) {
            throw new IllegalStateException("Avvia il comando da un terminale interattivo senza argomenti.");
        }
        char[] password = console.readPassword("Password amministratore: ");
        char[] conferma = null;
        try {
            conferma = console.readPassword("Conferma password: ");
            if (password == null || password.length < 16 || !Arrays.equals(password, conferma)) {
                throw new IllegalArgumentException("Usa almeno 16 caratteri e verifica che le password coincidano.");
            }
            var encoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
            console.printf("%s%n", encoder.encode(CharBuffer.wrap(password)));
        } finally {
            if (password != null) Arrays.fill(password, '\0');
            if (conferma != null) Arrays.fill(conferma, '\0');
        }
    }
}
