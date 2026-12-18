package it.atelierdauria.vendita;

import java.sql.SQLException;
import it.atelierdauria.vendita.dao.CheckoutDao;
import it.atelierdauria.vendita.service.*;
import org.springframework.jdbc.UncategorizedSQLException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CheckoutTest {
    final CheckoutDao dao = mock(CheckoutDao.class);
    final AccessoVendite accesso = mock(AccessoVendite.class);
    final CheckoutService checkout = new CheckoutService(dao,accesso);
    final Consegna dati = new Consegna("Anna","Via Roma","12","84100","Salerno","SA","12345");
    @BeforeEach void cliente() { when(accesso.cliente()).thenReturn(7L); }
    @Test void tc31_1_ospite() {
        var anonimo = new CheckoutService(dao,new AccessoVendite());
        assertEquals(401,assertThrows(ProblemaVendita.class,()->anonimo.inoltra(dati)).stato().value());
        verifyNoInteractions(dao);
    }
    @ParameterizedTest @CsvSource({"51005,409","51003,400","51004,403","51002,503","51006,409","1205,409","0,503"})
    void erroreSqlSenzaRipetizione(int codice, int stato) {
        when(dao.inoltra(7,dati)).thenThrow(new UncategorizedSQLException("checkout","",
                new SQLException("test","",codice)));
        assertEquals(stato,assertThrows(ProblemaVendita.class,()->checkout.inoltra(dati)).stato().value());
        verify(dao,times(1)).inoltra(7,dati);
    }
    @Test void tc31_3_consegnaIncompleta() {
        assertThrows(ProblemaVendita.class,()->new Consegna("Anna","Via Roma","12","  ","Salerno","SA","123"));
    }
    @Test void tc31_4_disponibilitaInsufficiente() {
        when(dao.inoltra(7,dati)).thenReturn(new CheckoutDao.Esito(null,"variante-9",2));
        var problema=assertThrows(ProblemaVendita.class,()->checkout.inoltra(dati));
        assertEquals("Variante variante-9: disponibili 2 unità.",problema.getMessage());
    }
    @Test void confermaRestituisceIdentificativo() {
        when(dao.inoltra(7,dati)).thenReturn(new CheckoutDao.Esito(54L,null,null));
        assertEquals("54",checkout.inoltra(dati).idOrdine());
    }
}
