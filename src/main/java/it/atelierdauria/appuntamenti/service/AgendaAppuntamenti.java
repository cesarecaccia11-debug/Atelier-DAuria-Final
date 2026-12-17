package it.atelierdauria.appuntamenti.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static it.atelierdauria.appuntamenti.service.ErroreAppuntamento.Codice.*;

@Component
@EnableConfigurationProperties(RegoleAgenda.class)
public class AgendaAppuntamenti {
    private final RegoleAgenda regole;
    private final Clock clock;

    @Autowired
    public AgendaAppuntamenti(RegoleAgenda regole) {
        this(regole, Clock.systemUTC());
    }

    AgendaAppuntamenti(RegoleAgenda regole, Clock clock) {
        this.regole = regole;
        this.clock = clock;
    }

    List<String> sedi() {
        return regole.sedi().stream().map(RegoleAgenda.Sede::nome).toList();
    }

    RegoleAgenda.Sede sede(String nome) {
        if (nome == null) {
            if (regole.sedi().size() == 1) {
                return regole.sedi().getFirst();
            }
            throw new ErroreAppuntamento(SEDE_NON_VALIDA, "Configura un’unica sede per le prenotazioni.");
        }
        return regole.sedi().stream().filter(sede -> sede.nome().equalsIgnoreCase(nome)).findFirst()
                .orElseThrow(() -> new ErroreAppuntamento(SEDE_NON_VALIDA, "Seleziona una sede dell’agenda."));
    }

    List<LocalTime> fasce(RegoleAgenda.Sede sede, LocalDate data) {
        ZonedDateTime adesso = clock.instant().atZone(sede.fusoOrario());
        if (data == null || data.isBefore(adesso.toLocalDate()) || data.getYear() > 9999
                || sede.chiusure().contains(data)) {
            return List.of();
        }

        List<LocalTime> orari = new ArrayList<>();
        for (RegoleAgenda.Intervallo intervallo : sede.intervalli()) {
            if (intervallo.giorno() != data.getDayOfWeek()) {
                continue;
            }
            int fine = intervallo.fine().toSecondOfDay();
            int durata = sede.durataMinuti() * 60;
            for (int secondo = intervallo.inizio().toSecondOfDay(); secondo + durata <= fine; secondo += durata) {
                LocalTime ora = LocalTime.ofSecondOfDay(secondo);
                LocalDateTime inizio = data.atTime(ora);
                LocalDateTime termine = inizio.plusMinutes(sede.durataMinuti());
                var fuso = sede.fusoOrario().getRules();
                var offsets = fuso.getValidOffsets(inizio);
                var offsetsFine = fuso.getValidOffsets(termine);
                if (offsets.size() == 1 && offsets.equals(offsetsFine)
                        && inizio.toInstant(offsets.getFirst()).isAfter(adesso.toInstant())) {
                    orari.add(ora);
                }
            }
        }
        return List.copyOf(orari);
    }

    LocalDateTime verificaFascia(RegoleAgenda.Sede sede, LocalDate data, LocalTime ora) {
        if (data == null) {
            throw new ErroreAppuntamento(DATA_NON_DISPONIBILE, "Seleziona la data dell’appuntamento.");
        }
        if (ora == null) {
            throw new ErroreAppuntamento(ORARIO_NON_VALIDO, "Seleziona l’orario dell’appuntamento.");
        }
        List<LocalTime> orari = fasce(sede, data);
        if (orari.isEmpty()) {
            throw new ErroreAppuntamento(DATA_NON_DISPONIBILE, "La data selezionata non è disponibile.");
        }
        if (!orari.contains(ora)) {
            throw new ErroreAppuntamento(ORARIO_NON_VALIDO, "L’orario selezionato non è previsto dall’agenda.");
        }
        return data.atTime(ora);
    }
}
