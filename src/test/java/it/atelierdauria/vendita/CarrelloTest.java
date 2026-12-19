package it.atelierdauria.vendita;

import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.vendita.dao.CarrelloDao;
import it.atelierdauria.vendita.service.*;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CarrelloTest {
    final CarrelloDao dao = mock(CarrelloDao.class);
    final AccessoVendite accesso = mock(AccessoVendite.class);
    final CarrelloService service = new CarrelloService(accesso,dao);
    @BeforeEach void cliente() { when(accesso.cliente()).thenReturn(7L); }
    @Test void aggiuntaValida() {
        when(dao.disponibilita("variante-2")).thenReturn(3);
        service.imposta("variante-2",3,true);
        verify(dao).inserisci(7,"variante-2",3);
    }
    @Test void modificaSostituisce() {
        when(dao.quantita(7,"variante-2")).thenReturn(2);
        when(dao.disponibilita("variante-2")).thenReturn(3);
        service.imposta("variante-2",3,false);
        verify(dao).modifica(7,"variante-2",3);
    }
    @ParameterizedTest @ValueSource(ints={0,-1})
    void quantitaNonPositiva(int q) {
        assertThrows(ProblemaVendita.class,()->service.imposta("variante-2",q,true));
        verifyNoInteractions(dao);
    }
    @Test void idVarianteNonValidoNonAccedeAlDao() {
        assertEquals(400, assertThrows(ProblemaVendita.class, () -> service.imposta("a/b", 1, true)).stato().value());
        assertEquals(400, assertThrows(ProblemaVendita.class, () -> service.rimuovi("a".repeat(256))).stato().value());
        verifyNoInteractions(dao);
    }
    @Test void sommaSuperaGiacenza() {
        when(dao.quantita(7,"variante-2")).thenReturn(Integer.MAX_VALUE);
        when(dao.disponibilita("variante-2")).thenReturn(Integer.MAX_VALUE);
        assertThrows(ProblemaVendita.class,()->service.imposta("variante-2",1,true));
        verify(dao,never()).modifica(anyLong(),anyString(),anyInt());
    }
    @Test void aggiuntaCumulativaPariAllaGiacenza() {
        when(dao.quantita(7,"variante-2")).thenReturn(2);
        when(dao.disponibilita("variante-2")).thenReturn(3);
        service.imposta("variante-2",1,true);
        verify(dao).modifica(7,"variante-2",3);
    }
    @Test void sostituzioneRigaAssente() {
        assertEquals(404,assertThrows(ProblemaVendita.class,()->service.imposta("variante-2",1,false)).stato().value());
        verify(dao,never()).inserisci(anyLong(),anyString(),anyInt());
        verify(dao,never()).modifica(anyLong(),anyString(),anyInt());
    }
    @Test void sostituzioneOltreGiacenza() {
        when(dao.quantita(7,"variante-2")).thenReturn(2);
        when(dao.disponibilita("variante-2")).thenReturn(2);
        assertEquals(409,assertThrows(ProblemaVendita.class,()->service.imposta("variante-2",3,false)).stato().value());
        verify(dao,never()).modifica(anyLong(),anyString(),anyInt());
    }
    @Test void aggiuntaDiVarianteNonVendibile() {
        assertEquals(409,assertThrows(ProblemaVendita.class,()->service.imposta("variante-2",1,true)).stato().value());
        verify(dao,never()).inserisci(anyLong(),anyString(),anyInt());
    }
    @Test void rimuoveSoloDalProprioCarrello() {
        when(dao.rimuovi(7,"variante-2")).thenReturn(1);
        service.rimuovi("variante-2");
        verify(dao).rimuovi(7,"variante-2");
    }
    @Test void totaleDecimale() {
        var variante = new Carrello.Variante("variante-2","Abito",Taglia.M,new BigDecimal("9.7123"), null);
        when(dao.righe(7)).thenReturn(List.of(new Carrello.Riga(variante,3)));
        assertEquals(new BigDecimal("29.1369"),service.carrello().subtotale());
    }
}
