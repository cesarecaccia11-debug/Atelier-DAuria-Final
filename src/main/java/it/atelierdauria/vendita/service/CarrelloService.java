package it.atelierdauria.vendita.service;

import it.atelierdauria.vendita.Carrello;
import it.atelierdauria.vendita.dao.CarrelloDao;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.springframework.http.HttpStatus.*;

@Service
public class CarrelloService {
    private final AccessoVendite accesso;
    private final CarrelloDao dao;
    public CarrelloService(AccessoVendite accesso, CarrelloDao dao) {
        this.accesso = accesso;
        this.dao = dao;
    }
    public Carrello carrello() { return Carrello.da(dao.righe(accesso.cliente())); }
    public List<Carrello.Variante> varianti() {
        accesso.cliente();
        return dao.varianti();
    }
    @Transactional
    public void imposta(long variante, int quantita, boolean aggiungi) {
        long cliente = accesso.cliente();
        if (quantita <= 0 || variante <= 0)
            throw new ProblemaVendita(BAD_REQUEST, "Variante e quantità devono essere interi positivi.");
        dao.bloccaCarrello(cliente);
        int precedente = dao.quantita(cliente,variante);
        if (!aggiungi && precedente == 0) throw assente();
        long totale = aggiungi ? (long) precedente + quantita : quantita;
        int disponibili = dao.disponibilita(variante);
        if (totale > disponibili)
            throw new ProblemaVendita(CONFLICT, "Variante " + variante + ": disponibili " + disponibili + " unità.");
        if (precedente == 0) dao.inserisci(cliente,variante,(int) totale);
        else dao.modifica(cliente,variante,(int) totale);
    }
    @Transactional
    public void rimuovi(long variante) {
        long cliente = accesso.cliente();
        dao.bloccaCarrello(cliente);
        if (dao.rimuovi(cliente,variante) == 0) throw assente();
    }
    private ProblemaVendita assente() { return new ProblemaVendita(NOT_FOUND, "Riga assente dal carrello."); }
}
