package it.atelierdauria.catalogo.service;

import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.ProdottoInput;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;

/** Subject del Protection Proxy per la consultazione e la gestione del catalogo. */
public interface CatalogoService {
    List<ProdottoCatalogo> cerca(String testo);

    Optional<ProdottoCatalogo> dettagli(long idProdotto);

    Optional<ProdottoCatalogo> dettagliPerAmministrazione(long idProdotto);

    List<ProdottoCatalogo> cercaPerAmministrazione(String testo);

    ProdottoCatalogo inserisci(ProdottoInput input);

    ProdottoCatalogo modifica(long idProdotto, ProdottoInput input);

    void disattiva(long idProdotto);

    String caricaImmagine(MultipartFile file);
}
