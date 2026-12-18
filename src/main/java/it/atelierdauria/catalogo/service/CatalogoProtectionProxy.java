package it.atelierdauria.catalogo.service;

import it.atelierdauria.catalogo.CatalogoException;
import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.ProdottoInput;
import it.atelierdauria.utenti.service.Autenticazione;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/** Protection Proxy: lascia pubbliche consultazione e ricerca e protegge le operazioni admin. */
@Service
@Primary
public class CatalogoProtectionProxy implements CatalogoService {
    private final CatalogoService reale;
    private final CatalogoIdentitaCorrente identitaCorrente;

    public CatalogoProtectionProxy(@Qualifier("catalogoServiceReale") CatalogoService reale,
                                   CatalogoIdentitaCorrente identitaCorrente) {
        if (reale instanceof CatalogoProtectionProxy) {
            throw new IllegalArgumentException("Il proxy non può delegare a un altro proxy.");
        }
        this.reale = reale;
        this.identitaCorrente = identitaCorrente;
    }

    @Override
    public List<ProdottoCatalogo> cerca(String testo) {
        return reale.cerca(testo);
    }

    @Override
    public Optional<ProdottoCatalogo> dettagli(String idProdotto) {
        return reale.dettagli(idProdotto);
    }

    @Override
    public Optional<ProdottoCatalogo> dettagliPerAmministrazione(String idProdotto) {
        richiediAmministratore();
        return reale.dettagliPerAmministrazione(idProdotto);
    }

    @Override
    public List<ProdottoCatalogo> cercaPerAmministrazione(String testo) {
        richiediAmministratore();
        return reale.cercaPerAmministrazione(testo);
    }

    @Override
    public ProdottoCatalogo inserisci(ProdottoInput input) {
        richiediAmministratore();
        return reale.inserisci(input);
    }

    @Override
    public ProdottoCatalogo modifica(String idProdotto, ProdottoInput input) {
        richiediAmministratore();
        return reale.modifica(idProdotto, input);
    }

    @Override
    public void disattiva(String idProdotto) {
        richiediAmministratore();
        reale.disattiva(idProdotto);
    }

    @Override
    public String caricaImmagine(MultipartFile file) {
        richiediAmministratore();
        return reale.caricaImmagine(file);
    }

    private void richiediAmministratore() {
        Optional<Autenticazione.Identita> identita = identitaCorrente.identita();
        if (identita.isEmpty()) {
            throw new CatalogoException(HttpStatus.UNAUTHORIZED, "Accedi con un account amministratore.");
        }
        if (identita.get().ruolo() != Autenticazione.Ruolo.AMMINISTRATORE) {
            throw new CatalogoException(HttpStatus.FORBIDDEN, "Operazione riservata all'amministratore.");
        }
    }
}
