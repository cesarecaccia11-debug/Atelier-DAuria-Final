package it.atelierdauria.catalogo.service;

import it.atelierdauria.catalogo.CatalogoException;
import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.ProdottoInput;
import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.catalogo.TipoProdotto;
import it.atelierdauria.catalogo.VarianteCatalogo;
import it.atelierdauria.catalogo.dao.CatalogoDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

class CatalogoServiceRealeTest {
    private CatalogoDao dao;
    private CatalogoServiceReale service;

    @BeforeEach
    void prepara() {
        dao = mock(CatalogoDao.class);
        service = new CatalogoServiceReale(dao, mock(CatalogoImmaginiStorage.class));
    }

    @Test
    void rifiutaNomeObbligatorioAssenteComeNelTc21_2() {
        CatalogoException errore = assertThrows(CatalogoException.class,
                () -> service.inserisci(inputAbito(null, new BigDecimal("350.00"), null, variantiAbito())));
        assertEquals(400, errore.status().value());
        verifyNoInteractions(dao);
    }

    @Test
    void rifiutaPrezzoAssenteComeNelTc21_3() {
        CatalogoException errore = assertThrows(CatalogoException.class,
                () -> service.inserisci(inputAbito("Abito Adele", null, null, variantiAbito())));
        assertTrue(errore.getMessage().contains("prezzo"));
        verifyNoInteractions(dao);
    }

    @Test
    void rifiutaPrezzoNegativo() {
        CatalogoException errore = assertThrows(CatalogoException.class,
                () -> service.inserisci(inputAbito("Abito Adele", new BigDecimal("-1"), null, variantiAbito())));
        assertTrue(errore.getMessage().contains("prezzo"));
        verifyNoInteractions(dao);
    }

    @Test
    void rifiutaQuantitaTagliaMancanteComeNelTc21_4() {
        List<ProdottoInput.VarianteInput> parziali = variantiAbito().stream()
                .filter(variante -> variante.taglia() != Taglia.M).toList();
        CatalogoException errore = assertThrows(CatalogoException.class,
                () -> service.inserisci(inputAbito("Abito Adele", new BigDecimal("350.00"), null, parziali)));
        assertTrue(errore.getMessage().contains("taglie"));
        verifyNoInteractions(dao);
    }

    @Test
    void rifiutaQuantitaNullaEQuantitaNegativa() {
        var conQuantitaAssente = variantiAbito().stream().map(variante -> variante.taglia() == Taglia.M
                ? new ProdottoInput.VarianteInput(Taglia.M, null) : variante).toList();
        assertThrows(CatalogoException.class, () -> service.inserisci(
                inputAbito("Abito Adele", new BigDecimal("350.00"), null, conQuantitaAssente)));
        var conQuantitaNegativa = variantiAbito().stream().map(variante -> variante.taglia() == Taglia.M
                ? new ProdottoInput.VarianteInput(Taglia.M, -1) : variante).toList();
        assertThrows(CatalogoException.class, () -> service.inserisci(
                inputAbito("Abito Adele", new BigDecimal("350.00"), null, conQuantitaNegativa)));
        verifyNoInteractions(dao);
    }

    @Test
    void inserisceAbitoSenzaImmagineConTutteLeVariantiComeNelTc21_5() {
        var input = inputAbito("Abito Adele", new BigDecimal("350.00"), null, variantiAbito());
        var salvato = prodotto(42, null, variantiCatalogo());
        when(dao.inserisci(input)).thenReturn(42L);
        when(dao.dettagli(42L, true)).thenReturn(Optional.of(salvato));

        var risultato = service.inserisci(input);

        assertEquals(42L, risultato.idProdotto());
        assertEquals(6, risultato.varianti().size());
        assertEquals(0, risultato.varianti().getLast().quantitaDisponibile());
        assertFalse(risultato.immagine() != null);
        verify(dao).inserisci(input);
    }

    @Test
    void inserisceProdottoConRiferimentoImmagineComeNelTc21_6() {
        var input = inputAbito("Abito Adele", new BigDecimal("350.00"), "/immagini/adele_cover.jpg", variantiAbito());
        when(dao.inserisci(input)).thenReturn(43L);
        when(dao.dettagli(43L, true)).thenReturn(Optional.of(prodotto(43, input.immagine(), variantiCatalogo())));

        assertEquals("/immagini/adele_cover.jpg", service.inserisci(input).immagine());
    }

    @Test
    void richiedeLaTagliaUnicaPerUnAccessorio() {
        var input = new ProdottoInput(TipoProdotto.ACCESSORIO, "Borsa", null, null, null, null,
                new BigDecimal("120.00"), null, null, List.of(new ProdottoInput.VarianteInput(Taglia.UNICA, 0)));
        when(dao.inserisci(input)).thenReturn(44L);
        when(dao.dettagli(44L, true)).thenReturn(Optional.of(new ProdottoCatalogo(44, TipoProdotto.ACCESSORIO,
                "Borsa", null, null, null, null, input.prezzo(), true, null, null,
                List.of(new VarianteCatalogo(1, Taglia.UNICA, 0, true)), 0)));

        assertEquals(Taglia.UNICA, service.inserisci(input).varianti().getFirst().taglia());
    }

    @Test
    void modificaProdottoEVarianteInUnUnicoServizio() {
        var input = inputAbito("Abito Adele aggiornato", new BigDecimal("360.00"), null, variantiAbito());
        when(dao.modifica(42L, input)).thenReturn(true);
        when(dao.dettagli(42L, true)).thenReturn(Optional.of(prodotto(42, null, variantiCatalogo())));

        service.modifica(42L, input);

        verify(dao).modifica(42L, input);
        verify(dao).dettagli(42L, true);
    }

    @Test
    void disattivaProdottoSenzaCancellarlo() {
        when(dao.disattiva(42L)).thenReturn(true);
        service.disattiva(42L);
        verify(dao).disattiva(42L);
    }

    @Test
    void cercaCatalogoSenzaIncludereDisattivati() {
        when(dao.cerca("sera", false)).thenReturn(List.of(prodotto(42, null, List.of())));
        assertEquals(1, service.cerca("sera").size());
        verify(dao).cerca("sera", false);
    }

    private static ProdottoInput inputAbito(String nome, BigDecimal prezzo, String immagine,
                                             List<ProdottoInput.VarianteInput> varianti) {
        return new ProdottoInput(TipoProdotto.ABITO, nome, "Abito da sera", "Blu navy", "Seta",
                immagine, prezzo, "Armani", "Elegante", varianti);
    }

    private static List<ProdottoInput.VarianteInput> variantiAbito() {
        return List.of(new ProdottoInput.VarianteInput(Taglia.XS, 2), new ProdottoInput.VarianteInput(Taglia.S, 4),
                new ProdottoInput.VarianteInput(Taglia.M, 8), new ProdottoInput.VarianteInput(Taglia.L, 3),
                new ProdottoInput.VarianteInput(Taglia.XL, 1), new ProdottoInput.VarianteInput(Taglia.XXL, 0));
    }

    private static List<VarianteCatalogo> variantiCatalogo() {
        return List.of(new VarianteCatalogo(1, Taglia.XS, 2, true), new VarianteCatalogo(2, Taglia.S, 4, true),
                new VarianteCatalogo(3, Taglia.M, 8, true), new VarianteCatalogo(4, Taglia.L, 3, true),
                new VarianteCatalogo(5, Taglia.XL, 1, true), new VarianteCatalogo(6, Taglia.XXL, 0, true));
    }

    private static ProdottoCatalogo prodotto(long id, String immagine, List<VarianteCatalogo> varianti) {
        return new ProdottoCatalogo(id, TipoProdotto.ABITO, "Abito Adele", "Abito da sera", "Blu navy", "Seta",
                immagine, new BigDecimal("350.00"), true, "Armani", "Elegante", varianti, 18);
    }
}
