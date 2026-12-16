package it.atelierdauria.catalogo.service;

import it.atelierdauria.catalogo.CatalogoException;
import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.ProdottoInput;
import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.catalogo.TipoProdotto;
import it.atelierdauria.catalogo.dao.CatalogoDao;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** RealSubject del Protection Proxy: regole applicative e transazioni del catalogo. */
@Service("catalogoServiceReale")
public class CatalogoServiceReale implements CatalogoService {
    private static final List<Taglia> TAGLIE_ABITO = List.of(
            Taglia.XS, Taglia.S, Taglia.M, Taglia.L, Taglia.XL, Taglia.XXL);

    private final CatalogoDao dao;
    private final CatalogoImmaginiStorage immagini;

    public CatalogoServiceReale(CatalogoDao dao, CatalogoImmaginiStorage immagini) {
        this.dao = dao;
        this.immagini = immagini;
    }

    @Override
    public List<ProdottoCatalogo> cerca(String testo) {
        return dao.cerca(testo, false);
    }

    @Override
    public Optional<ProdottoCatalogo> dettagli(long idProdotto) {
        if (idProdotto < 1) {
            throw CatalogoException.richiestaNonValida("Identificativo prodotto non valido.");
        }
        return dao.dettagli(idProdotto, false);
    }

    @Override
    public Optional<ProdottoCatalogo> dettagliPerAmministrazione(long idProdotto) {
        if (idProdotto < 1) {
            throw CatalogoException.richiestaNonValida("Identificativo prodotto non valido.");
        }
        return dao.dettagli(idProdotto, true);
    }

    @Override
    public List<ProdottoCatalogo> cercaPerAmministrazione(String testo) {
        return dao.cerca(testo, true);
    }

    @Override
    @Transactional
    public ProdottoCatalogo inserisci(ProdottoInput input) {
        valida(input);
        long id = dao.inserisci(input);
        return dao.dettagli(id, true).orElseThrow(() -> new IllegalStateException("Prodotto appena inserito non trovato."));
    }

    @Override
    @Transactional
    public ProdottoCatalogo modifica(long idProdotto, ProdottoInput input) {
        if (idProdotto < 1) {
            throw CatalogoException.richiestaNonValida("Identificativo prodotto non valido.");
        }
        valida(input);
        if (!dao.modifica(idProdotto, input)) {
            throw CatalogoException.nonTrovato();
        }
        return dao.dettagli(idProdotto, true).orElseThrow(CatalogoException::nonTrovato);
    }

    @Override
    @Transactional
    public void disattiva(long idProdotto) {
        if (idProdotto < 1) {
            throw CatalogoException.richiestaNonValida("Identificativo prodotto non valido.");
        }
        if (!dao.disattiva(idProdotto)) {
            throw CatalogoException.nonTrovato();
        }
    }

    @Override
    public String caricaImmagine(MultipartFile file) {
        return immagini.salva(file);
    }

    static void valida(ProdottoInput input) {
        if (input == null) {
            throw CatalogoException.richiestaNonValida("Inserisci i dati del prodotto.");
        }
        if (input.tipo() == null) {
            throw CatalogoException.richiestaNonValida("Seleziona il tipo di prodotto.");
        }
        obbligatorio(input.nome(), "Il nome del prodotto è obbligatorio.");
        if (input.nome().trim().length() > 160) {
            throw CatalogoException.richiestaNonValida("Il nome può contenere al massimo 160 caratteri.");
        }
        lunghezza(input.descrizione(), 1000, "La descrizione può contenere al massimo 1000 caratteri.");
        lunghezza(input.colore(), 100, "Il colore può contenere al massimo 100 caratteri.");
        lunghezza(input.materiale(), 200, "Il materiale può contenere al massimo 200 caratteri.");
        lunghezza(input.immagine(), 2048, "Il riferimento immagine può contenere al massimo 2048 caratteri.");
        if (input.prezzo() == null) {
            throw CatalogoException.richiestaNonValida("Il prezzo è obbligatorio.");
        }
        if (input.prezzo().signum() < 0 || input.prezzo().precision() > 19 || input.prezzo().scale() > 4) {
            throw CatalogoException.richiestaNonValida("Inserisci un prezzo valido, non negativo e con al massimo 4 decimali.");
        }
        if (input.tipo() == TipoProdotto.ABITO) {
            obbligatorio(input.designer(), "Il designer è obbligatorio per un abito.");
            obbligatorio(input.stile(), "Lo stile è obbligatorio per un abito.");
            lunghezza(input.designer(), 255, "Il designer può contenere al massimo 255 caratteri.");
            lunghezza(input.stile(), 100, "Lo stile può contenere al massimo 100 caratteri.");
        }
        Map<Taglia, Integer> quantita = new EnumMap<>(Taglia.class);
        if (input.varianti() == null) {
            throw CatalogoException.richiestaNonValida("Indica la quantità disponibile per ogni taglia.");
        }
        for (ProdottoInput.VarianteInput variante : input.varianti()) {
            if (variante == null || variante.taglia() == null || variante.quantitaDisponibile() == null) {
                throw CatalogoException.richiestaNonValida("Ogni variante deve avere una taglia e una quantità.");
            }
            if (variante.quantitaDisponibile() < 0) {
                throw CatalogoException.richiestaNonValida("La quantità disponibile non può essere negativa.");
            }
            if (quantita.putIfAbsent(variante.taglia(), variante.quantitaDisponibile()) != null) {
                throw CatalogoException.richiestaNonValida("Non puoi indicare due volte la stessa taglia.");
            }
        }
        List<Taglia> richieste = input.tipo() == TipoProdotto.ABITO ? TAGLIE_ABITO : List.of(Taglia.UNICA);
        if (quantita.size() != richieste.size() || !quantita.keySet().containsAll(richieste)) {
            String taglie = input.tipo() == TipoProdotto.ABITO ? "XS, S, M, L, XL e XXL" : "UNICA";
            throw CatalogoException.richiestaNonValida("Indica una quantità, anche zero, per tutte le taglie richieste: " + taglie + ".");
        }
    }

    private static void obbligatorio(String value, String message) {
        if (value == null || value.isBlank()) {
            throw CatalogoException.richiestaNonValida(message);
        }
    }

    private static void lunghezza(String value, int max, String message) {
        if (value != null && value.length() > max) {
            throw CatalogoException.richiestaNonValida(message);
        }
    }
}
