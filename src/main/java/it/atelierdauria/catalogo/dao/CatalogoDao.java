package it.atelierdauria.catalogo.dao;

import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.ProdottoInput;

import java.util.List;
import java.util.Optional;

/** Persistenza Spring JDBC del catalogo prodotti. */
public interface CatalogoDao {
    List<ProdottoCatalogo> cerca(String testo, boolean includiDisattivi);
    Optional<ProdottoCatalogo> dettagli(long idProdotto, boolean includiDisattivi);
    long inserisci(ProdottoInput input);
    boolean modifica(long idProdotto, ProdottoInput input);
    boolean disattiva(long idProdotto);
}
