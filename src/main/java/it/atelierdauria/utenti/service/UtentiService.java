package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.CharBuffer;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class UtentiService {
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+$");
    private static final Pattern REQUISITI_PASSWORD = Pattern.compile(
            "(?s)(?=.*\\p{Lu})(?=.*\\p{Ll})(?=.*\\p{Nd})(?=.*[\\p{P}\\p{S}]).*");

    private final UtenteRegistratoDao utentiDao;
    private final PasswordEncoder passwordEncoder;
    private final Autenticazione autenticazione;

    public UtentiService(UtenteRegistratoDao utentiDao, PasswordEncoder passwordEncoder, Autenticazione autenticazione) {
        this.utentiDao = utentiDao;
        this.passwordEncoder = passwordEncoder;
        this.autenticazione = autenticazione;
    }

    public ProfiloCliente registraCliente(DatiRegistrazioneCliente dati) {
        if (dati == null) {
            throw new DatiNonValidiException("Compila tutti i campi obbligatori.");
        }
        try {
            validaAnagrafica(dati.email(), dati.nome(), dati.cognome(), dati.indirizzo(),
                    dati.prefissoTelefonico(), dati.telefono(), dati.dataDiNascita());
            validaPassword(dati.password(), dati.confermaPassword());
            String email = dati.email().trim();
            if (utentiDao.emailInUso(email)) {
                throw new EmailGiaUtilizzataException();
            }
            String hash = passwordEncoder.encode(CharBuffer.wrap(dati.password()));
            if (!hash.startsWith("$argon2id$")) {
                throw new IllegalStateException("L'encoder non ha prodotto un hash Argon2id.");
            }
            DatiRegistrazioneCliente normalizzati = new DatiRegistrazioneCliente(email,
                    dati.nome().trim(), dati.cognome().trim(), dati.prefissoTelefonico().trim(),
                    dati.telefono().trim(), dati.indirizzo().trim(), dati.dataDiNascita(),
                    dati.password(), dati.confermaPassword());
            String id = utentiDao.creaCliente(normalizzati, hash);
            return new ProfiloCliente(id, email, normalizzati.nome(), normalizzati.cognome(),
                    normalizzati.dataDiNascita(), normalizzati.indirizzo(),
                    normalizzati.prefissoTelefonico(), normalizzati.telefono());
        } catch (DataAccessException ex) {
            if (emailDuplicata(ex)) {
                throw new EmailGiaUtilizzataException();
            }
            throw new ErroreUtenti("Non è stato possibile completare la registrazione.", ex);
        } finally {
            azzera(dati.password());
            azzera(dati.confermaPassword());
        }
    }

    public ProfiloCliente profilo(String idCliente) {
        return utentiDao.trovaProfilo(idCliente).orElseThrow(AccountNonTrovatoException::new);
    }

    public ProfiloCliente aggiornaProfilo(String idCliente, DatiAggiornamentoProfilo dati) {
        if (dati == null) {
            throw new DatiNonValidiException("Compila tutti i campi obbligatori.");
        }
        try {
            validaAnagrafica(dati.email(), dati.nome(), dati.cognome(), dati.indirizzo(),
                    dati.prefissoTelefonico(), dati.telefono(), dati.dataDiNascita());
            ProfiloCliente corrente = profilo(idCliente);
            String email = dati.email().trim();
            if (!corrente.email().toLowerCase(Locale.ROOT).equals(email.toLowerCase(Locale.ROOT))
                    && utentiDao.emailInUsoPerAltroCliente(email, idCliente)) {
                throw new EmailGiaUtilizzataException();
            }

            String nuovoHash = null;
            char[] password = dati.nuovaPassword();
            char[] conferma = dati.confermaNuovaPassword();
            boolean passwordVuota = password == null || password.length == 0;
            boolean confermaVuota = conferma == null || conferma.length == 0;
            if (!passwordVuota || !confermaVuota) {
                char[] passwordCorrente = dati.passwordCorrente();
                if (passwordCorrente == null || passwordCorrente.length == 0) {
                    throw new DatiNonValidiException("Inserisci la password attuale per cambiarla.");
                }
                Autenticazione.Identita identita = autenticazione.autentica(corrente.email(), passwordCorrente)
                        .orElseThrow(() -> new DatiNonValidiException("La password attuale non è corretta."));
                if (identita.ruolo() != Autenticazione.Ruolo.CLIENTE
                        || !identita.identificativo().equals(idCliente)) {
                    throw new DatiNonValidiException("La password attuale non è corretta.");
                }
                validaPassword(password, conferma);
                nuovoHash = passwordEncoder.encode(CharBuffer.wrap(password));
                if (!nuovoHash.startsWith("$argon2id$")) {
                    throw new IllegalStateException("L'encoder non ha prodotto un hash Argon2id.");
                }
            }
            DatiAggiornamentoProfilo normalizzati = new DatiAggiornamentoProfilo(email,
                    dati.nome().trim(), dati.cognome().trim(), dati.prefissoTelefonico().trim(),
                    dati.telefono().trim(), dati.indirizzo().trim(), dati.dataDiNascita(), null, null, null);
            if (utentiDao.aggiornaProfilo(idCliente, normalizzati, nuovoHash) != 1) {
                throw new AccountNonTrovatoException();
            }
            return profilo(idCliente);
        } catch (DataAccessException ex) {
            if (dati.email() != null && !dati.email().isBlank()
                    && emailInUsoDopoErrore(dati.email().trim(), idCliente)) {
                throw new EmailGiaUtilizzataException();
            }
            throw new ErroreUtenti("Non è stato possibile aggiornare il profilo.", ex);
        } finally {
            azzera(dati.nuovaPassword());
            azzera(dati.confermaNuovaPassword());
            azzera(dati.passwordCorrente());
        }
    }

    public void disattivaAccount(String idCliente) {
        if (!utentiDao.disattivaCliente(idCliente)) {
            throw new AccountNonTrovatoException();
        }
    }

    static void validaPassword(char[] password, char[] confermaPassword) {
        if (password == null || password.length == 0 || confermaPassword == null || confermaPassword.length == 0) {
            throw new DatiNonValidiException("Inserisci la password e la relativa conferma.");
        }
        int differenza = password.length ^ confermaPassword.length;
        int lunghezza = Math.max(password.length, confermaPassword.length);
        for (int i = 0; i < lunghezza; i++) {
            char caratterePassword = i < password.length ? password[i] : 0;
            char carattereConferma = i < confermaPassword.length ? confermaPassword[i] : 0;
            differenza |= caratterePassword ^ carattereConferma;
        }
        if (differenza != 0) {
            throw new DatiNonValidiException("Le password inserite non coincidono.");
        }
        if (password.length < 8 || password.length > 128
                || !REQUISITI_PASSWORD.matcher(CharBuffer.wrap(password)).matches()) {
            throw new DatiNonValidiException(
                    "Usa da 8 a 128 caratteri con una maiuscola, una minuscola, un numero e un carattere speciale.");
        }
    }

    private static void validaAnagrafica(String email, String nome, String cognome, String indirizzo,
                                         String prefisso, String telefono, java.time.LocalDate nascita) {
        richiediTesto(nome, 100, "Nome");
        richiediTesto(cognome, 100, "Cognome");
        richiediTesto(email, 255, "Email");
        if (!EMAIL.matcher(email.trim()).matches()) {
            throw new DatiNonValidiException("Inserisci un indirizzo email valido.");
        }
        richiediTesto(indirizzo, 255, "Indirizzo");
        richiediTesto(prefisso, 8, "Prefisso telefonico");
        richiediTesto(telefono, 30, "Numero di telefono");
        if (nascita == null) {
            throw new DatiNonValidiException("Inserisci la data di nascita.");
        }
    }

    private static void richiediTesto(String valore, int lunghezzaMassima, String campo) {
        if (valore == null || valore.isBlank()) {
            throw new DatiNonValidiException("Il campo " + campo + " è obbligatorio.");
        }
        if (valore.trim().length() > lunghezzaMassima) {
            throw new DatiNonValidiException("Il campo " + campo + " supera la lunghezza consentita.");
        }
    }

    private boolean emailInUsoDopoErrore(String email, String idCliente) {
        try {
            return utentiDao.emailInUsoPerAltroCliente(email, idCliente);
        } catch (DataAccessException ignored) {
            return false;
        }
    }

    private static boolean emailDuplicata(DataAccessException errore) {
        if (errore instanceof DuplicateKeyException) return true;
        for (Throwable causa = errore; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql) {
                for (Throwable dettaglio : sql) {
                    if (dettaglio instanceof SQLException esito
                            && (esito.getErrorCode() == 2601 || esito.getErrorCode() == 2627
                            || esito.getErrorCode() == 51001)) return true;
                }
            }
        }
        return false;
    }

    private static void azzera(char[] password) {
        if (password != null) {
            Arrays.fill(password, '\0');
        }
    }
}
