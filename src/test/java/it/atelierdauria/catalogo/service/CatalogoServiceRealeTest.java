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
    void rifiutaValoriCheNonEntranoNelleColonneSql() {
        assertThrows(CatalogoException.class, () -> service.inserisci(
                inputAbito("é".repeat(9), BigDecimal.TEN, null, variantiAbito())));
        assertThrows(CatalogoException.class, () -> service.inserisci(
                inputAbito("Nome valido", BigDecimal.TEN, "é".repeat(51), variantiAbito())));
        assertThrows(CatalogoException.class, () -> service.inserisci(
                inputAbito("Nome valido", new BigDecimal("1E+15"), null, variantiAbito())));
        assertThrows(CatalogoException.class, () -> service.inserisci(
                inputAbito("Nome valido", new BigDecimal("1000000000000000.00"), null, variantiAbito())));
        verifyNoInteractions(dao);
    }

    @Test
    void richiedeUnTipoNonVuotoPerLAccessorio() {
        var input = new ProdottoInput(TipoProdotto.ACCESSORIO, "Borsa", null, null, null, null,
                BigDecimal.TEN, null, null, " ", List.of(new ProdottoInput.VarianteInput(Taglia.UNICA, 1)));
        assertTrue(assertThrows(CatalogoException.class, () -> service.inserisci(input))
                .getMessage().contains("tipo"));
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
        var salvato = prodotto("abito-42", null, variantiCatalogo());
        when(dao.inserisci(input)).thenReturn("abito-42");
        when(dao.dettagli("abito-42", true)).thenReturn(Optional.of(salvato));

        var risultato = service.inserisci(input);

        assertEquals("abito-42", risultato.idProdotto());
        assertEquals(6, risultato.varianti().size());
        assertEquals(0, risultato.varianti().getLast().quantitaDisponibile());
        assertFalse(risultato.immagine() != null);
        verify(dao).inserisci(input);
    }

    @Test
    void inserisceProdottoConRiferimentoImmagineComeNelTc21_6() {
        var input = inputAbito("Abito Adele", new BigDecimal("350.00"), "/immagini/adele_cover.jpg", variantiAbito());
        when(dao.inserisci(input)).thenReturn("abito-43");
        when(dao.dettagli("abito-43", true)).thenReturn(Optional.of(prodotto("abito-43", input.immagine(), variantiCatalogo())));

        assertEquals("/immagini/adele_cover.jpg", service.inserisci(input).immagine());
    }

    @Test
    void richiedeLaTagliaUnicaPerUnAccessorio() {
        var input = new ProdottoInput(TipoProdotto.ACCESSORIO, "Borsa", null, null, null, null,
                new BigDecimal("120.00"), null, null, "Borsa", List.of(new ProdottoInput.VarianteInput(Taglia.UNICA, 0)));
        when(dao.inserisci(input)).thenReturn("accessorio-44");
        when(dao.dettagli("accessorio-44", true)).thenReturn(Optional.of(new ProdottoCatalogo("accessorio-44", TipoProdotto.ACCESSORIO,
                "Borsa", null, null, null, null, input.prezzo(), true, null, null, "Borsa",
                List.of(new VarianteCatalogo("var-1", Taglia.UNICA, 0, true)), 0)));

        assertEquals(Taglia.UNICA, service.inserisci(input).varianti().getFirst().taglia());
    }

    @Test
    void modificaProdottoEVarianteInUnUnicoServizio() {
        var input = inputAbito("Abito Alba", new BigDecimal("360.00"), null, variantiAbito());
        when(dao.modifica("abito-42", input)).thenReturn(true);
        when(dao.dettagli("abito-42", true)).thenReturn(Optional.of(prodotto("abito-42", null, variantiCatalogo())));

        service.modifica("abito-42", input);

        verify(dao).modifica("abito-42", input);
        verify(dao).dettagli("abito-42", true);
    }

    @Test
    void disattivaProdottoSenzaCancellarlo() {
        when(dao.disattiva("abito-42")).thenReturn(true);
        service.disattiva("abito-42");
        verify(dao).disattiva("abito-42");
    }

    @Test
    void cercaCatalogoSenzaIncludereDisattivati() {
        when(dao.cerca("sera", false)).thenReturn(List.of(prodotto("abito-42", null, List.of())));
        assertEquals(1, service.cerca("sera").size());
        verify(dao).cerca("sera", false);
    }

    private static ProdottoInput inputAbito(String nome, BigDecimal prezzo, String immagine,
                                             List<ProdottoInput.VarianteInput> varianti) {
        return new ProdottoInput(TipoProdotto.ABITO, nome, "Abito da sera", "Blu navy", "Seta",
                immagine, prezzo, "Armani", "Elegante", null, varianti);
    }

    private static List<ProdottoInput.VarianteInput> variantiAbito() {
        return List.of(new ProdottoInput.VarianteInput(Taglia.XS, 2), new ProdottoInput.VarianteInput(Taglia.S, 4),
                new ProdottoInput.VarianteInput(Taglia.M, 8), new ProdottoInput.VarianteInput(Taglia.L, 3),
                new ProdottoInput.VarianteInput(Taglia.XL, 1), new ProdottoInput.VarianteInput(Taglia.XXL, 0));
    }

    private static List<VarianteCatalogo> variantiCatalogo() {
        return List.of(new VarianteCatalogo("var-1", Taglia.XS, 2, true), new VarianteCatalogo("var-2", Taglia.S, 4, true),
                new VarianteCatalogo("var-3", Taglia.M, 8, true), new VarianteCatalogo("var-4", Taglia.L, 3, true),
                new VarianteCatalogo("var-5", Taglia.XL, 1, true), new VarianteCatalogo("var-6", Taglia.XXL, 0, true));
    }

    private static ProdottoCatalogo prodotto(String id, String immagine, List<VarianteCatalogo> varianti) {
        return new ProdottoCatalogo(id, TipoProdotto.ABITO, "Abito Adele", "Abito da sera", "Blu navy", "Seta",
                immagine, new BigDecimal("350.00"), true, "Armani", "Elegante", null, varianti, 18);
    }
}
