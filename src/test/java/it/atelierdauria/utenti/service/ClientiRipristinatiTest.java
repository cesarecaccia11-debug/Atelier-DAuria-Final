package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClientiRipristinatiTest {
    @Test
    void dueClientiConHashCopiatiMantengonoAccessiEIdentificativiDistinti() {
        var encoder = SicurezzaUtentiConfiguration.encoderArgon2();
        var dao = mock(UtenteRegistratoDao.class);
        String primaPassword = UUID.randomUUID().toString();
        String secondaPassword = UUID.randomUUID().toString();
        String primoHash = encoder.encode(primaPassword);
        String secondoHash = encoder.encode(secondaPassword);
        when(dao.trovaCredenziale("primo@example.invalid")).thenReturn(Optional.of(
                new CredenzialeAccount("7", primoHash, Autenticazione.Ruolo.CLIENTE, true)));
        when(dao.trovaCredenziale("secondo@example.invalid")).thenReturn(Optional.of(
                new CredenzialeAccount("29", secondoHash, Autenticazione.Ruolo.CLIENTE, true)));
        var accesso = new AutenticazioneService(dao, encoder);

        assertThat(accesso.autentica("primo@example.invalid", primaPassword.toCharArray()))
                .contains(new Autenticazione.Identita("7", Autenticazione.Ruolo.CLIENTE));
        assertThat(accesso.autentica("secondo@example.invalid", secondaPassword.toCharArray()))
                .contains(new Autenticazione.Identita("29", Autenticazione.Ruolo.CLIENTE));
        assertThat(accesso.autentica("secondo@example.invalid", primaPassword.toCharArray())).isEmpty();
        assertThat(accesso.autentica("primo@example.invalid", secondaPassword.toCharArray())).isEmpty();
    }
}
