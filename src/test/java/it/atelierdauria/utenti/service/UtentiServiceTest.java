package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UtentiServiceTest {
    @Mock
    UtenteRegistratoDao utentiDao;
    @Mock
    PasswordEncoder passwordEncoder;
    @Mock
    Autenticazione autenticazione;

    private UtentiService service;

    @BeforeEach
    void setUp() {
        service = new UtentiService(utentiDao, passwordEncoder, autenticazione);
    }

    @Test
    void registraClienteConDatiValidiEHashArgon2id() {
        DatiRegistrazioneCliente dati = datiValidi();
        ProfiloCliente profilo = profilo();
        when(utentiDao.emailInUso("arianna@example.com")).thenReturn(false);
        when(passwordEncoder.encode(any(CharSequence.class))).thenReturn("$argon2id$v=19$hash");
        when(utentiDao.creaCliente(any(), anyString())).thenReturn("42");

        ProfiloCliente creato = service.registraCliente(dati);

        assertThat(creato).isEqualTo(profilo);
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(utentiDao).creaCliente(any(DatiRegistrazioneCliente.class), hash.capture());
        assertThat(hash.getValue()).startsWith("$argon2id$").doesNotContain("Arianna12.");
        assertThat(dati.password()).containsOnly('\0');
        assertThat(dati.confermaPassword()).containsOnly('\0');
    }

    @Test
    void rifiutaNomeObbligatorioMancante() {
        DatiRegistrazioneCliente dati = new DatiRegistrazioneCliente("arianna@example.com", " ", "Santarpia",
                "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19),
                chars("Arianna12."), chars("Arianna12."));

        assertThatThrownBy(() -> service.registraCliente(dati))
                .isInstanceOf(DatiNonValidiException.class)
                .hasMessageContaining("Nome");
        verify(utentiDao, never()).creaCliente(any(), anyString());
    }

    @Test
    void rifiutaEmailMancanteEFormatoNonValido() {
        DatiRegistrazioneCliente emailMancante = datiValidi();
        DatiRegistrazioneCliente emailNonValida = new DatiRegistrazioneCliente("arianna.example.com", "Arianna",
                "Santarpia", "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19),
                chars("Arianna12."), chars("Arianna12."));

        assertThatThrownBy(() -> service.registraCliente(new DatiRegistrazioneCliente(" ", "Arianna", "Santarpia",
                "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19),
                emailMancante.password(), emailMancante.confermaPassword())))
                .isInstanceOf(DatiNonValidiException.class).hasMessageContaining("Email");
        assertThatThrownBy(() -> service.registraCliente(emailNonValida))
                .isInstanceOf(DatiNonValidiException.class).hasMessageContaining("valido");
        verify(utentiDao, never()).creaCliente(any(), anyString());
    }

    @Test
    void rifiutaPasswordVuotaOMancata() {
        DatiRegistrazioneCliente dati = new DatiRegistrazioneCliente("arianna@example.com", "Arianna", "Santarpia",
                "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19),
                chars("Arianna12."), new char[0]);

        assertThatThrownBy(() -> service.registraCliente(dati))
                .isInstanceOf(DatiNonValidiException.class).hasMessageContaining("password");
        verify(utentiDao, never()).creaCliente(any(), anyString());
    }

    @Test
    void rifiutaPasswordCheNonCoincidono() {
        DatiRegistrazioneCliente dati = new DatiRegistrazioneCliente("arianna@example.com", "Arianna", "Santarpia",
                "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19),
                chars("Arianna12."), chars("Diversa12."));

        assertThatThrownBy(() -> service.registraCliente(dati))
                .isInstanceOf(DatiNonValidiException.class).hasMessageContaining("non coincidono");
        verify(utentiDao, never()).creaCliente(any(), anyString());
    }

    @Test
    void rifiutaPasswordDebolePrimaDiConsultareIlDatabase() {
        String[] nonValide = {"Ab1!", "minuscola1!", "MAIUSCOLA1!", "SenzaNumero!", "SenzaSimbolo1",
                "Ab1!" + "a".repeat(125)};
        for (String password : nonValide) {
            assertThatThrownBy(() -> UtentiService.validaPassword(chars(password), chars(password)))
                    .isInstanceOf(DatiNonValidiException.class);
        }
        UtentiService.validaPassword(chars("Ésempio7?"), chars("Ésempio7?"));
    }

    @Test
    void traduceIlConflittoDelTriggerSenzaRileggereLAccount() {
        DatiRegistrazioneCliente dati = datiValidi();
        when(passwordEncoder.encode(any(CharSequence.class))).thenReturn("$argon2id$v=19$hash");
        when(utentiDao.creaCliente(any(), anyString())).thenThrow(
                new DataAccessResourceFailureException("fixture", new java.sql.SQLException("fixture", "S0001", 51001)));

        assertThatThrownBy(() -> service.registraCliente(dati)).isInstanceOf(EmailGiaUtilizzataException.class);
        verify(utentiDao).emailInUso("arianna@example.com");
    }

    @Test
    void rifiutaEmailGiaUsata() {
        DatiRegistrazioneCliente dati = datiValidi();
        when(utentiDao.emailInUso("arianna@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.registraCliente(dati))
                .isInstanceOf(EmailGiaUtilizzataException.class);
        verify(passwordEncoder, never()).encode(any(CharSequence.class));
        verify(utentiDao, never()).creaCliente(any(), anyString());
    }

    @Test
    void comunicaErroreQuandoIlSalvataggioNonRiesce() {
        DatiRegistrazioneCliente dati = datiValidi();
        when(utentiDao.emailInUso("arianna@example.com")).thenReturn(false);
        when(passwordEncoder.encode(any(CharSequence.class))).thenReturn("$argon2id$v=19$hash");
        when(utentiDao.creaCliente(any(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("database non disponibile"));

        assertThatThrownBy(() -> service.registraCliente(dati))
                .isInstanceOf(ErroreUtenti.class).hasMessageContaining("registrazione");
    }

    @Test
    void aggiornaIlProfiloSenzaCambiarePassword() {
        DatiAggiornamentoProfilo dati = new DatiAggiornamentoProfilo("arianna@example.com", "Arianna", "Santarpia",
                "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19), null, null, null);
        ProfiloCliente profilo = profilo();
        when(utentiDao.trovaProfilo("42")).thenReturn(java.util.Optional.of(profilo));
        when(utentiDao.aggiornaProfilo(eq("42"), any(), eq(null))).thenReturn(1);

        assertThat(service.aggiornaProfilo("42", dati)).isEqualTo(profilo);

        verify(utentiDao).aggiornaProfilo(eq("42"), any(DatiAggiornamentoProfilo.class), eq(null));
    }

    @Test
    void richiedePasswordAttualePerCambiarePassword() {
        DatiAggiornamentoProfilo dati = new DatiAggiornamentoProfilo("arianna@example.com", "Arianna", "Santarpia",
                "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19), null,
                chars("Nuova12."), chars("Nuova12."));
        when(utentiDao.trovaProfilo("42")).thenReturn(java.util.Optional.of(profilo()));

        assertThatThrownBy(() -> service.aggiornaProfilo("42", dati))
                .isInstanceOf(DatiNonValidiException.class).hasMessageContaining("password attuale");
        verify(utentiDao, never()).aggiornaProfilo(anyString(), any(), any());
    }

    @Test
    void aggiornaPasswordSoloDopoAverVerificatoQuellaAttuale() {
        char[] attuale = chars("Arianna12.");
        char[] nuova = chars("Nuova12.");
        char[] conferma = chars("Nuova12.");
        DatiAggiornamentoProfilo dati = new DatiAggiornamentoProfilo("arianna@example.com", "Arianna", "Santarpia",
                "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19), attuale,
                nuova, conferma);
        ProfiloCliente profilo = profilo();
        when(utentiDao.trovaProfilo("42")).thenReturn(java.util.Optional.of(profilo));
        when(autenticazione.autentica(eq("arianna@example.com"), any(char[].class)))
                .thenReturn(java.util.Optional.of(new Autenticazione.Identita("42", Autenticazione.Ruolo.CLIENTE)));
        when(passwordEncoder.encode(any(CharSequence.class))).thenReturn("$argon2id$v=19$updated");
        when(utentiDao.aggiornaProfilo(eq("42"), any(), eq("$argon2id$v=19$updated"))).thenReturn(1);

        assertThat(service.aggiornaProfilo("42", dati)).isEqualTo(profilo);

        verify(utentiDao).aggiornaProfilo(eq("42"), any(DatiAggiornamentoProfilo.class),
                eq("$argon2id$v=19$updated"));
        assertThat(attuale).containsOnly('\0');
        assertThat(nuova).containsOnly('\0');
        assertThat(conferma).containsOnly('\0');
    }

    @Test
    void disattivaAccountPerConservareRiferimentiStorici() {
        when(utentiDao.disattivaCliente("42")).thenReturn(true);

        service.disattivaAccount("42");

        verify(utentiDao).disattivaCliente("42");
    }

    private static DatiRegistrazioneCliente datiValidi() {
        return new DatiRegistrazioneCliente(" arianna@example.com ", " Arianna ", " Santarpia ",
                "+39", "3331234567", "Via Pioppelle 85", LocalDate.of(2005, 9, 19),
                chars("Arianna12."), chars("Arianna12."));
    }

    private static ProfiloCliente profilo() {
        return new ProfiloCliente("42", "arianna@example.com", "Arianna", "Santarpia",
                LocalDate.of(2005, 9, 19), "Via Pioppelle 85", "+39", "3331234567");
    }

    private static char[] chars(String value) {
        return value.toCharArray();
    }
}
