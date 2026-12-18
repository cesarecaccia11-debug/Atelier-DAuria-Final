package it.atelierdauria.appuntamenti.service;

import it.atelierdauria.appuntamenti.Appuntamento;
import it.atelierdauria.appuntamenti.StatoAppuntamento;
import it.atelierdauria.appuntamenti.dao.AppuntamentoDao;
import it.atelierdauria.utenti.service.Autenticazione.Identita;
import it.atelierdauria.utenti.service.Autenticazione.Ruolo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;

import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static it.atelierdauria.appuntamenti.service.ErroreAppuntamento.Codice.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GestioneAppuntamentiServiceTest {
    private static final String SEDE = "Sede di test";
    private static final LocalDate DATA = LocalDate.parse("2026-11-12");
    private static final LocalTime ORA = LocalTime.parse("10:00");
    private static final LocalDateTime FASCIA = DATA.atTime(ORA);
    private static final Identita CLIENTE = new Identita("7", Ruolo.CLIENTE);
    private static final Identita ADMIN = new Identita("CF-TEST", Ruolo.AMMINISTRATORE);
    private static final Appuntamento CONFERMATO = new Appuntamento(50, 7, SEDE, FASCIA, null,
            StatoAppuntamento.CONFERMATO);

    private final AgendaAppuntamenti agenda = new AgendaAppuntamenti(new RegoleAgenda(List.of(
            new RegoleAgenda.Sede(SEDE, ZoneId.of("Europe/Rome"), 30, List.of(
                    new RegoleAgenda.Intervallo(DayOfWeek.THURSDAY, ORA, ORA.plusHours(1))), Set.of()))),
            Clock.fixed(Instant.parse("2026-11-11T08:00:00Z"), ZoneOffset.UTC));

    @Mock AppuntamentoDao dao;
    @Mock ApplicationEventPublisher eventi;

    @Test
    void disponibilitaSottraeGliOrariConfermati() {
        when(dao.orariOccupati(SEDE, DATA)).thenReturn(Set.of(ORA));
        assertThat(service().disponibilita(CLIENTE, SEDE, DATA).orari()).containsExactly(ORA.plusMinutes(30));
    }

    @Test
    void prenotazioneValidaRestituisceLaConfermaEPubblicaEvento() {
        when(dao.inserisci(7, SEDE, FASCIA, null)).thenReturn(Optional.of(CONFERMATO));
        assertThat(service().prenota(CLIENTE, SEDE, DATA, ORA, " ")).isEqualTo(CONFERMATO);
        verify(eventi).publishEvent(new ModificaAppuntamento(50, ModificaAppuntamento.Tipo.PRENOTATO));
    }

    @Test
    void collisioneSulVincoloDiventaFasciaOccupata() {
        when(dao.inserisci(7, SEDE, FASCIA, null)).thenThrow(new DuplicateKeyException("conflitto simulato"));
        assertThatThrownBy(() -> service().prenota(CLIENTE, SEDE, DATA, ORA, null))
                .isInstanceOfSatisfying(ErroreAppuntamento.class,
                        errore -> assertThat(errore.codice()).isEqualTo(FASCIA_OCCUPATA));
        verifyNoInteractions(eventi);
    }

    @Test
    void orarioNonValidoNonScriveNelDatabase() {
        assertThatThrownBy(() -> service().prenota(CLIENTE, SEDE, DATA, ORA.plusMinutes(5), null))
                .isInstanceOfSatisfying(ErroreAppuntamento.class,
                        errore -> assertThat(errore.codice()).isEqualTo(ORARIO_NON_VALIDO));
        verifyNoInteractions(dao, eventi);
    }

    @Test
    void ospiteEAmministratoreNonPossonoPrenotarePerUnCliente() {
        assertThatThrownBy(() -> service().prenota(null, SEDE, DATA, ORA, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service().prenota(ADMIN, SEDE, DATA, ORA, null))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(dao, eventi);
    }

    @Test
    void ilClienteVedeECancellaSoloLePropriePrenotazioni() {
        var annullato = new Appuntamento(50, 7, SEDE, FASCIA, null, StatoAppuntamento.ANNULLATO);
        when(dao.delCliente(7)).thenReturn(List.of(CONFERMATO));
        when(dao.annulla(50, 7)).thenReturn(Optional.of(annullato));
        assertThat(service().miei(CLIENTE)).containsExactly(CONFERMATO);
        assertThat(service().annulla(CLIENTE, 50).stato()).isEqualTo(StatoAppuntamento.ANNULLATO);
        verify(dao).annulla(50, 7);
        verifyNoInteractions(eventi);
    }

    @Test
    void idAltruiNonRivelaLaPrenotazioneENonVieneAnnullato() {
        when(dao.delCliente(51, 7)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().mio(CLIENTE, 51))
                .isInstanceOfSatisfying(ErroreAppuntamento.class,
                        errore -> assertThat(errore.codice()).isEqualTo(NON_TROVATO));
        assertThatThrownBy(() -> service().annulla(CLIENTE, 51))
                .isInstanceOfSatisfying(ErroreAppuntamento.class,
                        errore -> assertThat(errore.codice()).isEqualTo(NON_TROVATO));
        verify(dao, never()).cerca(anyLong());
        verifyNoInteractions(eventi);
    }

    @Test
    void annullamentoRipetutoMantieneLoStatoAnnullato() {
        var annullato = new Appuntamento(50, 7, SEDE, FASCIA, null, StatoAppuntamento.ANNULLATO);
        when(dao.delCliente(50, 7)).thenReturn(Optional.of(annullato));
        assertThat(service().annulla(CLIENTE, 50)).isEqualTo(annullato);
        verifyNoInteractions(eventi);
    }

    @Test
    void clienteNonPuoVisualizzareOSpostareAppuntamentiComeAdmin() {
        assertThatThrownBy(() -> service().tutti(CLIENTE)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service().sposta(CLIENTE, 50, DATA, ORA))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(dao, eventi);
    }

    @Test
    void amministratoreSpostaLaFasciaMantenendoLoStato() {
        var nuovaFascia = FASCIA.plusMinutes(30);
        var aggiornato = new Appuntamento(50, 7, SEDE, nuovaFascia, null, StatoAppuntamento.CONFERMATO);
        when(dao.bloccaPerModifica(50)).thenReturn(Optional.of(CONFERMATO));
        when(dao.sposta(50, nuovaFascia)).thenReturn(aggiornato);
        assertThat(service().sposta(ADMIN, 50, DATA, nuovaFascia.toLocalTime())).isEqualTo(aggiornato);
        verify(eventi).publishEvent(new ModificaAppuntamento(50, ModificaAppuntamento.Tipo.SPOSTATO));
    }

    @Test
    void amministratoreNonSpostaUnaPrenotazioneAnnullata() {
        when(dao.bloccaPerModifica(50)).thenReturn(Optional.of(
                new Appuntamento(50, 7, SEDE, FASCIA, null, StatoAppuntamento.ANNULLATO)));
        assertThatThrownBy(() -> service().sposta(ADMIN, 50, DATA, ORA.plusMinutes(30)))
                .isInstanceOfSatisfying(ErroreAppuntamento.class,
                        errore -> assertThat(errore.codice()).isEqualTo(STATO_NON_MODIFICABILE));
        verify(dao, never()).sposta(anyLong(), any());
        verifyNoInteractions(eventi);
    }

    @Test
    void conflittoDuranteSpostamentoNonPubblicaUnaConferma() {
        when(dao.bloccaPerModifica(50)).thenReturn(Optional.of(CONFERMATO));
        when(dao.sposta(50, FASCIA.plusMinutes(30))).thenThrow(new DuplicateKeyException("conflitto simulato"));
        assertThatThrownBy(() -> service().sposta(ADMIN, 50, null, ORA.plusMinutes(30)))
                .isInstanceOfSatisfying(ErroreAppuntamento.class,
                        errore -> assertThat(errore.codice()).isEqualTo(FASCIA_OCCUPATA));
        verifyNoInteractions(eventi);
    }

    private GestioneAppuntamentiService service() {
        return new GestioneAppuntamentiService(dao, agenda, eventi);
    }
}
