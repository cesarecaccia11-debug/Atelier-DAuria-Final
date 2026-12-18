package it.atelierdauria.vendita.service;

import it.atelierdauria.catalogo.IdentificativoCatalogo;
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
    public void imposta(String variante, int quantita, boolean aggiungi) {
        long cliente = accesso.cliente();
        if (quantita <= 0 || !IdentificativoCatalogo.valido(variante))
            throw new ProblemaVendita(BAD_REQUEST, "Indica una variante valida e una quantità positiva.");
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
    public void rimuovi(String variante) {
        long cliente = accesso.cliente();
        if (!IdentificativoCatalogo.valido(variante))
            throw new ProblemaVendita(BAD_REQUEST, "Identificativo variante non valido.");
        dao.bloccaCarrello(cliente);
        if (dao.rimuovi(cliente,variante) == 0) throw assente();
    }
    private ProblemaVendita assente() { return new ProblemaVendita(NOT_FOUND, "Riga assente dal carrello."); }
}
