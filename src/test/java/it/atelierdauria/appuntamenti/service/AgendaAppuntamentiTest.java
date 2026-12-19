package it.atelierdauria.appuntamenti.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static it.atelierdauria.appuntamenti.service.ErroreAppuntamento.Codice.*;
import static org.assertj.core.api.Assertions.*;

class AgendaAppuntamentiTest {
    private static final Clock ORA = Clock.fixed(Instant.parse("2026-11-09T08:30:00Z"), ZoneOffset.UTC);
    private static final ZoneId FUSO = ZoneId.of("Europe/Rome");
    private static final RegoleAgenda.Sede SEDE = new RegoleAgenda.Sede("Sede di test", FUSO, 30, List.of(
            intervallo(DayOfWeek.MONDAY, "09:00", "11:15"),
            intervallo(DayOfWeek.MONDAY, "14:00", "15:00")), Set.of(LocalDate.parse("2026-11-16")));
    private final AgendaAppuntamenti agenda = new AgendaAppuntamenti(new RegoleAgenda(List.of(SEDE)), ORA);

    @Test
    void ilProfiloDemoOffreUnaSedeConFasceFutureDaLunediASabato() throws IOException {
        var yaml = new YamlPropertySourceLoader().load("demo", new ClassPathResource("application-demo.yml"));
        var regole = new Binder(ConfigurationPropertySources.from(yaml))
                .bind("atelier.appuntamenti", Bindable.of(RegoleAgenda.class)).get();
        var agendaDemo = new AgendaAppuntamenti(regole, ORA);
        assertThat(agendaDemo.sedi()).containsExactly("Atelier d’Auria");
        var sede = agendaDemo.sede(null);
        var lunedi = LocalDate.parse("2026-11-16");
        for (int giorno = 0; giorno < 6; giorno++) {
            assertThat(agendaDemo.fasce(sede, lunedi.plusDays(giorno))).hasSize(6)
                    .startsWith(LocalTime.of(10, 0)).endsWith(LocalTime.of(12, 30));
        }
        assertThat(agendaDemo.fasce(sede, lunedi.plusDays(6))).isEmpty();
    }

    @Test
    void restituisceSoloFasceFutureCompleteNeiDueIntervalli() {
        assertThat(agenda.fasce(SEDE, LocalDate.parse("2026-11-09")))
                .containsExactly(LocalTime.parse("10:00"), LocalTime.parse("10:30"),
                        LocalTime.parse("14:00"), LocalTime.parse("14:30"));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "assente", textBlock = """
            assente,    10:00,    DATA_NON_DISPONIBILE
            2026-11-09, assente,  ORARIO_NON_VALIDO
            2026-11-02, 10:00,    DATA_NON_DISPONIBILE
            2026-11-10, 10:00,    DATA_NON_DISPONIBILE
            2026-11-16, 10:00,    DATA_NON_DISPONIBILE
            2026-11-09, 09:30,    ORARIO_NON_VALIDO
            2026-11-09, 10:15,    ORARIO_NON_VALIDO
            2026-11-09, 10:00:01, ORARIO_NON_VALIDO
            2026-11-09, 11:00,    ORARIO_NON_VALIDO
            2026-11-09, 12:00,    ORARIO_NON_VALIDO
            """)
    void rifiutaLePartizioniNonPrenotabili(LocalDate data, LocalTime ora, ErroreAppuntamento.Codice codice) {
        assertThatThrownBy(() -> agenda.verificaFascia(SEDE, data, ora))
                .isInstanceOfSatisfying(ErroreAppuntamento.class, errore -> assertThat(errore.codice()).isEqualTo(codice));
    }

    @Test
    void accettaLaFasciaValidaAllInizioDellIntervallo() {
        var data = LocalDate.parse("2026-11-23");
        var ora = LocalTime.parse("09:00");
        assertThat(agenda.verificaFascia(SEDE, data, ora)).isEqualTo(data.atTime(ora));
    }

    @Test
    void escludeFasceAmbigueOAttraversateDalCambioOra() {
        var sede = new RegoleAgenda.Sede("Sede di test", FUSO, 30,
                List.of(intervallo(DayOfWeek.SUNDAY, "01:30", "04:00")), Set.of());
        var primaDelCambio = new AgendaAppuntamenti(new RegoleAgenda(List.of(sede)),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        assertThat(primaDelCambio.fasce(sede, LocalDate.parse("2026-03-29")))
                .containsExactly(LocalTime.parse("03:00"), LocalTime.parse("03:30"));
        assertThat(primaDelCambio.fasce(sede, LocalDate.parse("2026-10-25")))
                .containsExactly(LocalTime.parse("03:00"), LocalTime.parse("03:30"));
    }

    @Test
    void rifiutaUnaSedeSconosciutaERifiutaConfigurazioniSovrapposte() {
        assertThatThrownBy(() -> agenda.sede("altra sede")).isInstanceOfSatisfying(ErroreAppuntamento.class,
                errore -> assertThat(errore.codice()).isEqualTo(SEDE_NON_VALIDA));
        assertThatThrownBy(() -> new RegoleAgenda.Sede("Sede di test", FUSO, 30, List.of(
                intervallo(DayOfWeek.MONDAY, "09:00", "11:00"),
                intervallo(DayOfWeek.MONDAY, "10:00", "12:00")), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static RegoleAgenda.Intervallo intervallo(DayOfWeek giorno, String inizio, String fine) {
        return new RegoleAgenda.Intervallo(giorno, LocalTime.parse(inizio), LocalTime.parse(fine));
    }
}
