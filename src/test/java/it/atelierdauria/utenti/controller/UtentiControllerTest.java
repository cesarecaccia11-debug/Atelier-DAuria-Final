package it.atelierdauria.utenti.controller;

import it.atelierdauria.utenti.service.Autenticazione;
import it.atelierdauria.utenti.service.UtentiService;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UtentiControllerTest {
    @AfterEach
    void pulisciContesto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void loginSalvaLaSessioneSicuraConRuoloRestituitoDalContratto() {
        UtentiService utentiService = mock(UtentiService.class);
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        SecurityContextRepository repository = mock(SecurityContextRepository.class);
        SessionAuthenticationStrategy sessionStrategy = mock(SessionAuthenticationStrategy.class);
        UtentiController controller = new UtentiController(utentiService, authenticationManager,
                repository, sessionStrategy);
        Autenticazione.Identita identita = new Autenticazione.Identita("12", Autenticazione.Ruolo.CLIENTE);
        var authentication = UsernamePasswordAuthenticationToken.authenticated(identita, null,
                List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")));
        when(authenticationManager.authenticate(any())).thenReturn(authentication);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        char[] password = "segreta".toCharArray();

        var result = controller.login(new RichiestaJsonApi<>(new RichiestaJsonApi.DatiJsonApi<>(
                "credenziali", new LoginAttributes("cliente@example.com", password))), request, response);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
        assertThat(result.getBody().data().attributes()).containsEntry("ruolo", "CLIENTE");
        assertThat(password).containsOnly('\0');
        verify(sessionStrategy).onAuthentication(authentication, request, response);
        verify(repository).saveContext(any(), org.mockito.ArgumentMatchers.eq(request),
                org.mockito.ArgumentMatchers.eq(response));
    }

    @Test
    void logoutInvalidaLaSessioneEsistente() {
        UtentiController controller = new UtentiController(mock(UtentiService.class),
                mock(AuthenticationManager.class), mock(SecurityContextRepository.class),
                mock(SessionAuthenticationStrategy.class));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        HttpSession session = request.getSession(true);

        assertThatCode(() -> controller.logout(request, response, null)).doesNotThrowAnyException();

        assertThatThrownBy(session::getCreationTime).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void profiloDistingueLaSessioneAdminDalleRichiesteAnonime() {
        UtentiService utentiService = mock(UtentiService.class);
        UtentiController controller = new UtentiController(utentiService, mock(AuthenticationManager.class),
                mock(SecurityContextRepository.class), mock(SessionAuthenticationStrategy.class));

        assertThatThrownBy(() -> controller.profilo(null)).isInstanceOf(BadCredentialsException.class);
        var admin = UsernamePasswordAuthenticationToken.authenticated(
                new Autenticazione.Identita("RSSMRA80A01F839X", Autenticazione.Ruolo.AMMINISTRATORE), null,
                List.of(new SimpleGrantedAuthority("ROLE_AMMINISTRATORE")));
        assertThat(controller.profilo(admin).getBody().data().attributes())
                .containsOnlyKeys("autenticato", "ruolo")
                .containsEntry("ruolo", "AMMINISTRATORE");
        verify(utentiService, never()).profilo(any());
    }
}
