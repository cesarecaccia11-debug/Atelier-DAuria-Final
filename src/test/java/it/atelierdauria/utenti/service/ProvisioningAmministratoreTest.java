package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionOperations;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProvisioningAmministratoreTest {
    private static final String CF_FIXTURE = "ABCDEFGHIJKLMNOP";
    private static final String EMAIL_FIXTURE = "admin@example.invalid";

    private final UtenteRegistratoDao dao = mock(UtenteRegistratoDao.class);
    private final PasswordEncoder encoder = SicurezzaUtentiConfiguration.encoderArgon2();
    private final String passwordDiProva = UUID.randomUUID().toString();
    private final ProvisioningAmministratore provisioning = new ProvisioningAmministratore(
            dao, encoder, TransactionOperations.withoutTransaction());

    @Test
    void hashProdottoDalComandoAutenticaConIlRuoloLettoDalDatabase() {
        when(dao.creaPrimoAmministratore(eq(CF_FIXTURE), eq("Nome di prova"), eq("Cognome di prova"),
                eq(EMAIL_FIXTURE), anyString())).thenAnswer(chiamata -> {
            String hash = chiamata.getArgument(4);
            assertThat(hash.startsWith("$argon2id$")).isTrue();
            assertThat(encoder.matches(passwordDiProva, hash)).isTrue();
            when(dao.trovaCredenziale(EMAIL_FIXTURE)).thenReturn(Optional.of(
                    new CredenzialeAccount(CF_FIXTURE, hash, Autenticazione.Ruolo.AMMINISTRATORE, true)));
            return 1;
        });
        char[] password = passwordDiProva.toCharArray();
        char[] conferma = password.clone();
        assertThat(provisioning.creaPrimo("abcdefghijklmnop", " Nome di prova ", "Cognome di prova",
                EMAIL_FIXTURE, password, conferma)).isTrue();
        assertThat(password).containsOnly('\0');
        assertThat(conferma).containsOnly('\0');

        var autenticazione = new AutenticazioneService(dao, encoder);
        assertThat(autenticazione.autentica(EMAIL_FIXTURE, passwordDiProva.toCharArray()))
                .contains(new Autenticazione.Identita(CF_FIXTURE, Autenticazione.Ruolo.AMMINISTRATORE));
    }

    @Test
    void nonCreareSeIlDaoRifiutaIlPrimoInserimento() {
        char[] password = passwordDiProva.toCharArray();
        assertThat(provisioning.creaPrimo(CF_FIXTURE, "Nome", "Cognome", EMAIL_FIXTURE,
                password, password.clone())).isFalse();
    }

    @Test
    void confermaErrataNonAccedeAlDaoEAzzeraGliArray() {
        char[] password = passwordDiProva.toCharArray();
        char[] diversa = UUID.randomUUID().toString().toCharArray();
        assertThatThrownBy(() -> provisioning.creaPrimo(CF_FIXTURE, "Nome", "Cognome", EMAIL_FIXTURE,
                password, diversa)).isInstanceOf(IllegalArgumentException.class);
        assertThat(password).containsOnly('\0');
        assertThat(diversa).containsOnly('\0');
        verifyNoInteractions(dao);
    }
}
