package it.atelierdauria.utenti.service;

import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockFilterChain;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountAttivoFilterTest {
    @AfterEach
    void pulisciContesto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void invalidaLaSessioneQuandoIlClienteVieneDisattivato() throws Exception {
        UtenteRegistratoDao dao = mock(UtenteRegistratoDao.class);
        when(dao.identitaAttiva("42", Autenticazione.Ruolo.CLIENTE)).thenReturn(false);
        AccountAttivoFilter filter = new AccountAttivoFilter(dao);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpSession session = (MockHttpSession) request.getSession(true);
        var identita = new Autenticazione.Identita("42", Autenticazione.Ruolo.CLIENTE);
        var authentication = UsernamePasswordAuthenticationToken.authenticated(identita, null,
                List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        FilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThatThrownBy(session::getCreationTime).isInstanceOf(IllegalStateException.class);
    }
}
