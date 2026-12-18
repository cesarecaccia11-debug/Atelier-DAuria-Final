package it.atelierdauria.catalogo.service;

import it.atelierdauria.catalogo.CatalogoException;
import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.TipoProdotto;
import it.atelierdauria.utenti.service.Autenticazione;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CatalogoProtectionProxyTest {
    private CatalogoService reale;
    private CatalogoIdentitaCorrente identita;
    private CatalogoProtectionProxy proxy;

    @BeforeEach
    void prepara() {
        reale = mock(CatalogoService.class);
        identita = mock(CatalogoIdentitaCorrente.class);
        proxy = new CatalogoProtectionProxy(reale, identita);
    }

    @Test
    void ospitePuòConsultareSenzaIdentità() {
        var prodotto = new ProdottoCatalogo("borsa-1", TipoProdotto.ACCESSORIO, "Borsa", null, null, null, null,
                new BigDecimal("30"), true, null, null, "Borsa", List.of(), 0);
        when(reale.cerca("borsa")).thenReturn(List.of(prodotto));

        assertEquals(1, proxy.cerca("borsa").size());
        verify(reale).cerca("borsa");
    }

    @Test
    void ospiteNonPuòInserireComeNelTc21_1() {
        when(identita.identita()).thenReturn(Optional.empty());
        CatalogoException errore = assertThrows(CatalogoException.class, () -> proxy.inserisci(null));
        assertEquals(401, errore.status().value());
        verify(reale, never()).inserisci(null);
    }

    @Test
    void clienteRegistratoNonPuòModificareDisattivareONavigareNellAreaAdmin() {
        when(identita.identita()).thenReturn(Optional.of(
                new Autenticazione.Identita("100", Autenticazione.Ruolo.CLIENTE)));

        assertEquals(403, assertThrows(CatalogoException.class, () -> proxy.modifica("borsa-1", null)).status().value());
        assertEquals(403, assertThrows(CatalogoException.class, () -> proxy.disattiva("borsa-1")).status().value());
        assertEquals(403, assertThrows(CatalogoException.class, () -> proxy.cercaPerAmministrazione("")).status().value());
        assertEquals(403, assertThrows(CatalogoException.class, () -> proxy.dettagliPerAmministrazione("borsa-1")).status().value());
        verify(reale, never()).modifica("borsa-1", null);
        verify(reale, never()).disattiva("borsa-1");
    }

    @Test
    void amministratorePuòUsareLeOperazioniRiservate() {
        when(identita.identita()).thenReturn(Optional.of(
                new Autenticazione.Identita("RSSMRA80A01H501U", Autenticazione.Ruolo.AMMINISTRATORE)));
        when(reale.cercaPerAmministrazione("abito")).thenReturn(List.of());

        assertEquals(List.of(), proxy.cercaPerAmministrazione("abito"));
        verify(reale).cercaPerAmministrazione("abito");
    }
}
