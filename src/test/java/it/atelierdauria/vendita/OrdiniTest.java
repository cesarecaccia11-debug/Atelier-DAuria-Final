package it.atelierdauria.vendita;

import it.atelierdauria.utenti.service.Autenticazione.*;
import it.atelierdauria.vendita.service.*;
import it.atelierdauria.vendita.dao.OrdiniDao;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class OrdiniTest {
    final OrdiniDao dao = mock(OrdiniDao.class);
    final OrdiniService service = new OrdiniService(dao,new AccessoVendite());
    void login(Ruolo ruolo) {
        var id = new Identita(ruolo==Ruolo.CLIENTE ? "9" : "CF",ruolo);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(id,null,List.of()));
    }
    @AfterEach void logout() { SecurityContextHolder.clearContext(); }
    @Test void ordineAltruiNonVisibile() {
        login(Ruolo.CLIENTE);
        assertEquals(404,assertThrows(ProblemaVendita.class,()->service.dettaglioCliente(22)).stato().value());
        verify(dao).dettaglio(22,9L);
    }
    @Test void clienteNonVedeOrdiniRicevuti() {
        login(Ruolo.CLIENTE);
        assertThrows(ProblemaVendita.class,service::ricevuti);
        verifyNoInteractions(dao);
    }
    @Test void amministratoreConsultaOrdini() {
        login(Ruolo.AMMINISTRATORE);
        service.ricevuti();
        verify(dao).ricevuti();
    }
}
