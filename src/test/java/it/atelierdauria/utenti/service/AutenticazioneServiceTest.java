package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AutenticazioneServiceTest {
    @Mock
    UtenteRegistratoDao utentiDao;
    @Mock
    PasswordEncoder passwordEncoder;

    private AutenticazioneService autenticazione;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(any(CharSequence.class))).thenReturn("$argon2id$hash-fittizio");
        autenticazione = new AutenticazioneService(utentiDao, passwordEncoder);
    }

    @Test
    void autenticaClienteAttivoERestituisceIdStabile() {
        when(utentiDao.trovaCredenziale("cliente@example.com"))
                .thenReturn(Optional.of(new CredenzialeAccount("17", "$argon2id$cliente",
                        Autenticazione.Ruolo.CLIENTE, true)));
        when(passwordEncoder.matches(any(CharSequence.class), eq("$argon2id$cliente"))).thenReturn(true);
        char[] password = "segreta".toCharArray();

        Optional<Autenticazione.Identita> identita = autenticazione.autentica(" cliente@example.com ", password);

        assertThat(identita).contains(new Autenticazione.Identita("17", Autenticazione.Ruolo.CLIENTE));
        assertThat(password).containsOnly('\0');
    }

    @Test
    void autenticaAmministratorePreCensitoConRuoloDatabase() {
        when(utentiDao.trovaCredenziale("admin@example.com"))
                .thenReturn(Optional.of(new CredenzialeAccount("RSSMRA80A01F839X", "$argon2id$admin",
                        Autenticazione.Ruolo.AMMINISTRATORE, true)));
        when(passwordEncoder.matches(any(CharSequence.class), eq("$argon2id$admin"))).thenReturn(true);

        assertThat(autenticazione.autentica("admin@example.com", "segreta".toCharArray()))
                .contains(new Autenticazione.Identita("RSSMRA80A01F839X", Autenticazione.Ruolo.AMMINISTRATORE));
    }

    @Test
    void rifiutaPasswordErrataAccountDisattivatoEAccountAssente() {
        when(utentiDao.trovaCredenziale("cliente@example.com"))
                .thenReturn(Optional.of(new CredenzialeAccount("17", "$argon2id$cliente",
                        Autenticazione.Ruolo.CLIENTE, true)));
        when(passwordEncoder.matches(any(CharSequence.class), eq("$argon2id$cliente"))).thenReturn(false);
        when(utentiDao.trovaCredenziale("off@example.com"))
                .thenReturn(Optional.of(new CredenzialeAccount("18", "$argon2id$off",
                        Autenticazione.Ruolo.CLIENTE, false)));
        when(passwordEncoder.matches(any(CharSequence.class), eq("$argon2id$off"))).thenReturn(true);
        when(utentiDao.trovaCredenziale("missing@example.com")).thenReturn(Optional.empty());

        assertThat(autenticazione.autentica("cliente@example.com", "errata".toCharArray())).isEmpty();
        assertThat(autenticazione.autentica("off@example.com", "segreta".toCharArray())).isEmpty();
        assertThat(autenticazione.autentica("missing@example.com", "segreta".toCharArray())).isEmpty();
        verify(passwordEncoder).matches(any(CharSequence.class), eq("$argon2id$hash-fittizio"));
    }
}
