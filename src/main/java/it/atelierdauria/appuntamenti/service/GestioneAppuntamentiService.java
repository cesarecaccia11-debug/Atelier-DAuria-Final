package it.atelierdauria.appuntamenti.service;

import it.atelierdauria.appuntamenti.Appuntamento;
import it.atelierdauria.appuntamenti.StatoAppuntamento;
import it.atelierdauria.appuntamenti.dao.AppuntamentoDao;
import it.atelierdauria.utenti.service.Autenticazione.Identita;
import it.atelierdauria.utenti.service.Autenticazione.Ruolo;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static it.atelierdauria.appuntamenti.service.ErroreAppuntamento.Codice.*;

@Service
public class GestioneAppuntamentiService {
    private final AppuntamentoDao dao;
    private final AgendaAppuntamenti agenda;
    private final ApplicationEventPublisher eventi;

    public GestioneAppuntamentiService(AppuntamentoDao dao, AgendaAppuntamenti agenda,
                                       ApplicationEventPublisher eventi) {
        this.dao = dao;
        this.agenda = agenda;
        this.eventi = eventi;
    }

    public List<String> sedi(Identita identita) {
        richiediIdentita(identita);
        return agenda.sedi();
    }

    public Disponibilita disponibilita(Identita identita, String nomeSede, LocalDate data) {
        richiediIdentita(identita);
        RegoleAgenda.Sede sede = agenda.sede(nomeSede);
        List<LocalTime> pianificati = agenda.fasce(sede, data);
        if (pianificati.isEmpty()) {
            return new Disponibilita(sede.nome(), data, List.of(), List.of());
        }
        Set<LocalTime> occupati = dao.orariOccupati(sede.nome(), data);
        return new Disponibilita(sede.nome(), data,
                pianificati.stream().filter(ora -> !occupati.contains(ora)).toList(),
                pianificati.stream().filter(occupati::contains).toList());
    }

    public record Disponibilita(String sede, LocalDate data, List<LocalTime> orari, List<LocalTime> occupati) {}

    @Transactional
    public Appuntamento prenota(Identita identita, String nomeSede, LocalDate data, LocalTime ora, String nota) {
        long idCliente = richiediCliente(identita);
        RegoleAgenda.Sede sede = agenda.sede(nomeSede);
        var dataOra = agenda.verificaFascia(sede, data, ora);
        if (nota != null && nota.length() > 300) {
            throw new ErroreAppuntamento(NOTA_NON_VALIDA, "La nota può contenere al massimo 300 caratteri.");
        }
        String notaSalvata = nota == null || nota.isBlank() ? null : nota.strip();
        Appuntamento appuntamento;
        try {
            appuntamento = dao.inserisci(idCliente, sede.nome(), dataOra, notaSalvata)
                    .orElseThrow(() -> new AccessDeniedException("L’account cliente non è attivo."));
        } catch (DuplicateKeyException e) {
            throw fasciaOccupata();
        }
        eventi.publishEvent(new ModificaAppuntamento(appuntamento.id(), ModificaAppuntamento.Tipo.PRENOTATO));
        return appuntamento;
    }

    public List<Appuntamento> miei(Identita identita) {
        return dao.delCliente(richiediCliente(identita));
    }

    public Appuntamento mio(Identita identita, long id) {
        return dao.delCliente(id, richiediCliente(identita))
                .orElseThrow(GestioneAppuntamentiService::nonTrovato);
    }

    @Transactional
    public Appuntamento annulla(Identita identita, long id) {
        long idCliente = richiediCliente(identita);
        return dao.annulla(id, idCliente).or(() -> dao.delCliente(id, idCliente))
                .orElseThrow(GestioneAppuntamentiService::nonTrovato);
    }

    public List<Appuntamento> tutti(Identita identita) {
        richiediAmministratore(identita);
        return dao.tutti();
    }

    public Appuntamento dettaglioAdmin(Identita identita, long id) {
        richiediAmministratore(identita);
        return dao.cerca(id).orElseThrow(GestioneAppuntamentiService::nonTrovato);
    }

    @Transactional
    public Appuntamento sposta(Identita identita, long id, LocalDate data, LocalTime ora) {
        richiediAmministratore(identita);
        Appuntamento corrente = dao.bloccaPerModifica(id).orElseThrow(GestioneAppuntamentiService::nonTrovato);
        if (corrente.stato() != StatoAppuntamento.CONFERMATO) {
            throw new ErroreAppuntamento(STATO_NON_MODIFICABILE, "Solo una prenotazione confermata può essere spostata.");
        }
        var dataOra = corrente.dataOra();
        LocalDate nuovaData = data == null ? dataOra.toLocalDate() : data;
        LocalTime nuovaOra = ora == null ? dataOra.toLocalTime() : ora;
        if (dataOra.equals(nuovaData.atTime(nuovaOra))) {
            return corrente;
        }
        var nuovaFascia = agenda.verificaFascia(agenda.sede(corrente.sede()), nuovaData, nuovaOra);
        Appuntamento aggiornato;
        try {
            aggiornato = dao.sposta(id, nuovaFascia);
        } catch (DuplicateKeyException e) {
            throw fasciaOccupata();
        }
        eventi.publishEvent(new ModificaAppuntamento(id, ModificaAppuntamento.Tipo.SPOSTATO));
        return aggiornato;
    }

    private static void richiediAmministratore(Identita identita) {
        if (identita == null || identita.ruolo() != Ruolo.AMMINISTRATORE) {
            throw new AccessDeniedException("Operazione riservata agli amministratori.");
        }
    }

    private static void richiediIdentita(Identita identita) {
        if (identita == null || identita.ruolo() == null) {
            throw new AccessDeniedException("Accedi per usare l’agenda.");
        }
    }

    private static long richiediCliente(Identita identita) {
        if (identita == null || identita.ruolo() != Ruolo.CLIENTE) {
            throw new AccessDeniedException("Operazione riservata ai clienti.");
        }
        try {
            long id = Long.parseLong(identita.identificativo());
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Un identificativo che non rispetta il contratto condiviso non autorizza la richiesta.
        }
        throw new AccessDeniedException("Identità cliente non valida.");
    }

    private static ErroreAppuntamento fasciaOccupata() {
        return new ErroreAppuntamento(FASCIA_OCCUPATA, "La fascia è già occupata. Scegline un’altra.");
    }

    private static ErroreAppuntamento nonTrovato() {
        return new ErroreAppuntamento(NON_TROVATO, "Appuntamento non trovato.");
    }
}
