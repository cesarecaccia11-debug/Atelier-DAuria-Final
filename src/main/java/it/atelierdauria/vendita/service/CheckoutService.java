package it.atelierdauria.vendita.service;

import it.atelierdauria.vendita.Consegna;
import it.atelierdauria.vendita.dao.CheckoutDao;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import java.sql.SQLException;
import static org.springframework.http.HttpStatus.*;

@Service
public class CheckoutService {
    private final CheckoutDao dao;
    private final AccessoVendite accesso;
    public CheckoutService(CheckoutDao dao, AccessoVendite accesso) {
        this.dao = dao;
        this.accesso = accesso;
    }
    public record Conferma(String idOrdine, String messaggio) {}
    public Conferma inoltra(Consegna dati) {
        long cliente = accesso.cliente();
        if (dati == null) throw new ProblemaVendita(BAD_REQUEST, "Inserisci i dati di consegna.");
        try {
            var esito = dao.inoltra(cliente,dati);
            if (esito.ordine() != null)
                return new Conferma(esito.ordine().toString(),"Ordine registrato.");
            if (esito.variante() != null && esito.disponibili() != null)
                throw new ProblemaVendita(CONFLICT, "Variante " + esito.variante() + ": disponibili " + esito.disponibili() + " unità.");
            throw esitoIncerto();
        } catch (DataAccessException ex) {
            for (Throwable causa = ex; causa != null; causa = causa.getCause()) {
                if (causa instanceof SQLException sql) throw switch (sql.getErrorCode()) {
                    case 51003 -> new ProblemaVendita(BAD_REQUEST,"Dati di consegna non validi.");
                    case 51004 -> new ProblemaVendita(FORBIDDEN,"Account disattivato.");
                    case 51005 -> new ProblemaVendita(CONFLICT,"Il carrello è vuoto.");
                    case 51006, 1205 -> new ProblemaVendita(CONFLICT,"Operazione annullata. Ricontrolla il carrello.");
                    case 51002 -> new ProblemaVendita(SERVICE_UNAVAILABLE,"Checkout temporaneamente indisponibile.");
                    default -> esitoIncerto();
                };
            }
            throw esitoIncerto();
        }
    }
    private ProblemaVendita esitoIncerto() {
        return new ProblemaVendita(SERVICE_UNAVAILABLE,"Esito da verificare. Controlla lo storico ordini prima di riprovare.");
    }
}
