package it.atelierdauria.vendita.service;

import it.atelierdauria.vendita.Ordine;
import it.atelierdauria.vendita.dao.OrdiniDao;
import org.springframework.stereotype.Service;
import java.util.List;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class OrdiniService {
    private final OrdiniDao dao;
    private final AccessoVendite accesso;
    public OrdiniService(OrdiniDao dao, AccessoVendite accesso) {
        this.dao = dao;
        this.accesso = accesso;
    }
    public List<Ordine> storico() { return dao.delCliente(accesso.cliente()); }
    public List<Ordine> ricevuti() {
        accesso.amministratore();
        return dao.ricevuti();
    }
    public Ordine.Dettaglio dettaglioCliente(long ordine) { return dettaglio(ordine,accesso.cliente()); }
    public Ordine.Dettaglio dettaglioAmministrativo(long ordine) {
        accesso.amministratore();
        return dettaglio(ordine,null);
    }
    private Ordine.Dettaglio dettaglio(long ordine, Long cliente) {
        return dao.dettaglio(ordine,cliente).orElseThrow(()->new ProblemaVendita(NOT_FOUND,"Ordine non trovato."));
    }
}
