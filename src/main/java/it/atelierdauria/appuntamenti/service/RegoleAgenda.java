package it.atelierdauria.appuntamenti.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@ConfigurationProperties("atelier.appuntamenti")
public record RegoleAgenda(List<Sede> sedi) {
    public RegoleAgenda {
        sedi = sedi == null ? List.of() : List.copyOf(sedi);
        Set<String> nomi = new HashSet<>();
        for (Sede sede : sedi) {
            if (!nomi.add(sede.nome().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Ogni sede dell’agenda deve avere un nome distinto.");
            }
        }
    }

    public record Sede(String nome, ZoneId fusoOrario, int durataMinuti,
                       List<Intervallo> intervalli, Set<LocalDate> chiusure) {
        public Sede {
            if (nome == null || nome.isBlank() || !nome.equals(nome.strip()) || nome.length() > 100
                    || fusoOrario == null || durataMinuti < 1 || durataMinuti >= 1440) {
                throw new IllegalArgumentException("Nome, fuso orario o durata delle fasce della sede non validi.");
            }
            chiusure = chiusure == null ? Set.of() : Set.copyOf(chiusure);
            intervalli = intervalli == null ? List.of() : intervalli.stream()
                    .sorted(Comparator.comparing(Intervallo::giorno).thenComparing(Intervallo::inizio))
                    .toList();
            Intervallo precedente = null;
            for (Intervallo intervallo : intervalli) {
                if (intervallo.fine().toSecondOfDay() - intervallo.inizio().toSecondOfDay() < durataMinuti * 60) {
                    throw new IllegalArgumentException("Un intervallo è più breve della durata di una fascia.");
                }
                if (precedente != null && precedente.giorno() == intervallo.giorno()
                        && precedente.fine().isAfter(intervallo.inizio())) {
                    throw new IllegalArgumentException("Gli intervalli di una sede non possono sovrapporsi.");
                }
                precedente = intervallo;
            }
        }
    }

    public record Intervallo(DayOfWeek giorno, LocalTime inizio, LocalTime fine) {
        public Intervallo {
            if (giorno == null || inizio == null || fine == null || !inizio.isBefore(fine)
                    || inizio.toNanoOfDay() % 60_000_000_000L != 0
                    || fine.toNanoOfDay() % 60_000_000_000L != 0) {
                throw new IllegalArgumentException("Gli intervalli richiedono giorno e orari HH:mm crescenti.");
            }
        }
    }
}
