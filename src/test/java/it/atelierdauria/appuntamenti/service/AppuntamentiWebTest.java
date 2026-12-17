package it.atelierdauria.appuntamenti.service;

import com.jayway.jsonpath.JsonPath;
import it.atelierdauria.appuntamenti.Appuntamento;
import it.atelierdauria.appuntamenti.StatoAppuntamento;
import it.atelierdauria.appuntamenti.dao.AppuntamentoDao;
import it.atelierdauria.utenti.service.Autenticazione;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLTransientConnectionException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "AZURE_SQL_HOST=test.invalid", "AZURE_SQL_DATABASE=test",
        "AZURE_SQL_USERNAME=", "AZURE_SQL_PASSWORD=", "spring.sql.init.mode=never",
        "atelier.appuntamenti.sedi[0].nome=Sede test",
        "atelier.appuntamenti.sedi[0].fuso-orario=Europe/Rome",
        "atelier.appuntamenti.sedi[0].durata-minuti=30",
        "atelier.appuntamenti.sedi[0].intervalli[0].giorno=MONDAY",
        "atelier.appuntamenti.sedi[0].intervalli[0].inizio=10:00",
        "atelier.appuntamenti.sedi[0].intervalli[0].fine=11:00",
        "atelier.appuntamenti.sedi[0].chiusure[0]=2099-01-12"
})
class AppuntamentiWebTest {
    private static final String BASE = "/appuntamenti";
    private static final String API = BASE + "/api";
    private static final String JSON_API = "application/vnd.api+json";
    private static final String SEDE = "Sede test";
    private static final LocalDate DATA = LocalDate.parse("2099-01-05");
    private static final LocalTime ORA = LocalTime.parse("10:00");
    private static final LocalDateTime FASCIA = DATA.atTime(ORA);
    private static final String EMAIL = "persona@example.invalid";
    private static final long ID = 5001;
    private static final long CLIENTE = 7;

    @Autowired WebApplicationContext contesto;
    @Autowired FilterChainProxy filtri;
    @MockitoBean Autenticazione autenticazione;
    @MockitoBean AppuntamentoDao dao;
    @MockitoBean DataSource dataSource;
    @MockitoSpyBean RegistroAppuntamenti registro;

    private MockMvc mvc;
    private Connection connessione;

    @BeforeEach
    void prepara() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(contesto).addFilters(filtri).build();
        connessione = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connessione);
        when(connessione.getAutoCommit()).thenReturn(true);
    }

    @Test
    void tc_4_1_1_ospiteDeveAccedereAncheSeHaUnTokenCsrf() throws Exception {
        mvc.perform(get(BASE + "/index.html").accept("text/html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(BASE + "/login.html"));
        mvc.perform(get(BASE + "/login.html")).andExpect(status().isOk())
                .andExpect(header().exists("Content-Security-Policy"));
        var accesso = csrf(new MockHttpSession());
        mvc.perform(accesso.usa(post(API + "/prenotazioni")).contentType(JSON_API).content(prenota("2099-01-05", "10:00")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(dao, dataSource);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "assente", textBlock = """
            assente, 10:00, DATA_NON_DISPONIBILE
            2099-01-05, assente, ORARIO_NON_VALIDO
            2099-01-12, 10:00, DATA_NON_DISPONIBILE
            2099-01-05, 10:05, ORARIO_NON_VALIDO
            """)
    void tc_4_1_2_3_4_datiNonPrenotabili(String data, String ora, String errore) throws Exception {
        var accesso = accedi(Autenticazione.Ruolo.CLIENTE);
        mvc.perform(accesso.usa(post(API + "/prenotazioni")).contentType(JSON_API).content(prenota(data, ora)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].code").value(errore));
        verifyNoInteractions(dao);
        verify(registro, never()).registra(any());
    }

    @Test
    void tc_4_1_5_collisioneEsponeLoStatoDelConflittoEAnnullaLaTransazione() throws Exception {
        var accesso = accedi(Autenticazione.Ruolo.CLIENTE);
        when(dao.inserisci(CLIENTE, SEDE, FASCIA, null)).thenThrow(new DuplicateKeyException("conflitto simulato"));
        mvc.perform(accesso.usa(post(API + "/prenotazioni")).contentType(JSON_API).content(prenota("2099-01-05", "10:00")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errors[0].code").value("FASCIA_OCCUPATA"));
        verify(connessione).rollback();
        verify(connessione, never()).commit();
        verify(registro, never()).registra(any());
    }

    @Test
    void tc_4_1_6_fallimentoDelCommitNonMostraConfermaENonNotifica() throws Exception {
        var accesso = accedi(Autenticazione.Ruolo.CLIENTE);
        when(dao.inserisci(CLIENTE, SEDE, FASCIA, null)).thenReturn(Optional.of(confermato(FASCIA)));
        doThrow(new SQLTransientConnectionException("errore simulato")).when(connessione).commit();
        mvc.perform(accesso.usa(post(API + "/prenotazioni")).contentType(JSON_API).content(prenota("2099-01-05", "10:00")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errors[0].code").value("AGENDA_NON_ACCESSIBILE"));
        verify(registro, never()).registra(any());
    }

    @Test
    void tc_4_1_7_prenotazioneRestituisceConfermaEObserverParteDopoIlCommit() throws Exception {
        var accesso = accedi(Autenticazione.Ruolo.CLIENTE);
        when(dao.inserisci(CLIENTE, SEDE, FASCIA, null)).thenReturn(Optional.of(confermato(FASCIA)));
        doAnswer(invocazione -> {
            verify(registro, never()).registra(any());
            return null;
        }).when(connessione).commit();

        mvc.perform(accesso.usa(post(API + "/prenotazioni")).contentType(JSON_API).content(prenota("2099-01-05", "10:00")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost" + API + "/prenotazioni/" + ID))
                .andExpect(jsonPath("$.data.attributes.stato").value("CONFERMATO"))
                .andExpect(jsonPath("$.data.attributes.dataOra").value("2099-01-05T10:00:00"));
        verify(registro).registra(new ModificaAppuntamento(ID, ModificaAppuntamento.Tipo.PRENOTATO));

        when(dao.orariOccupati(SEDE, DATA)).thenReturn(Set.of(ORA));
        mvc.perform(get(API + "/disponibilita").session(accesso.sessione()).param("sede", SEDE)
                        .param("data", DATA.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.attributes.orari").isArray())
                .andExpect(jsonPath("$.data.attributes.orari.length()").value(1));
    }

    @Test
    void rf_ga_3_4_clientePuoLeggereEAnnullareSoltantoIlProprioAppuntamento() throws Exception {
        var accesso = accedi(Autenticazione.Ruolo.CLIENTE);
        when(dao.delCliente(CLIENTE)).thenReturn(List.of(confermato(FASCIA)));
        mvc.perform(get(API + "/prenotazioni").session(accesso.sessione())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(ID)))
                .andExpect(jsonPath("$.data[0].attributes.idCliente").doesNotExist());
        when(dao.annulla(ID, CLIENTE)).thenReturn(Optional.of(
                new Appuntamento(ID, CLIENTE, SEDE, FASCIA, null, StatoAppuntamento.ANNULLATO)));
        mvc.perform(accesso.usa(patch(API + "/prenotazioni/" + ID)).contentType(JSON_API)
                        .content(aggiorna(ID, "\"stato\":\"ANNULLATO\"")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.attributes.stato").value("ANNULLATO"));
        when(dao.orariOccupati(SEDE, DATA)).thenReturn(Set.of());
        mvc.perform(get(API + "/disponibilita").session(accesso.sessione()).param("sede", SEDE)
                        .param("data", DATA.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.attributes.orari.length()").value(2));
        mvc.perform(accesso.usa(patch(API + "/prenotazioni/" + (ID + 1))).contentType(JSON_API)
                        .content(aggiorna(ID + 1, "\"stato\":\"ANNULLATO\"")))
                .andExpect(status().isNotFound());
        mvc.perform(get(API + "/agenda").session(accesso.sessione())).andExpect(status().isForbidden());
    }

    @Test
    void rf_ga_5_6_amministratoreLeggeESpostaUnaPrenotazione() throws Exception {
        var accesso = accedi(Autenticazione.Ruolo.AMMINISTRATORE);
        when(dao.tutti()).thenReturn(List.of(confermato(FASCIA)));
        mvc.perform(get(API + "/agenda").session(accesso.sessione())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].attributes.idCliente").value(Long.toString(CLIENTE)));
        when(dao.bloccaPerModifica(ID)).thenReturn(Optional.of(confermato(FASCIA)));
        when(dao.sposta(ID, FASCIA.plusMinutes(30))).thenReturn(confermato(FASCIA.plusMinutes(30)));
        mvc.perform(accesso.usa(patch(API + "/agenda/" + ID)).contentType(JSON_API)
                        .content(aggiorna(ID, "\"ora\":\"10:30\"")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.attributes.dataOra").value("2099-01-05T10:30:00"))
                .andExpect(jsonPath("$.data.attributes.stato").value("CONFERMATO"));
        mvc.perform(get(API + "/prenotazioni").session(accesso.sessione())).andExpect(status().isForbidden());
    }

    @Test
    void rifiutaScrittureSenzaCsrfEServeLoScriptDellaPagina() throws Exception {
        var accesso = accedi(Autenticazione.Ruolo.CLIENTE);
        mvc.perform(get(BASE + "/index.html").session(accesso.sessione())).andExpect(status().isOk());
        mvc.perform(get(BASE + "/appuntamenti.js").session(accesso.sessione())).andExpect(status().isOk());
        mvc.perform(post(API + "/prenotazioni").session(accesso.sessione()).contentType(JSON_API)
                        .content(prenota("2099-01-05", "10:00")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(dao, dataSource);
    }

    @Test
    void logoutChiudeLaSessioneAppuntamenti() throws Exception {
        var accesso = accedi(Autenticazione.Ruolo.CLIENTE);
        mvc.perform(post(BASE + "/logout").session(accesso.sessione())
                        .param(accesso.parametro(), accesso.token()))
                .andExpect(redirectedUrl(BASE + "/login.html"));
        assertThat(accesso.sessione().isInvalid()).isTrue();
    }

    private Accesso accedi(Autenticazione.Ruolo ruolo) throws Exception {
        var iniziale = csrf(new MockHttpSession());
        String materialeTest = UUID.randomUUID().toString();
        var memoriaTemporanea = new AtomicReference<char[]>();
        when(autenticazione.autentica(eq(EMAIL), any(char[].class))).thenAnswer(invocazione -> {
            char[] password = invocazione.getArgument(1);
            assertThat(password).containsExactly(materialeTest.toCharArray());
            memoriaTemporanea.set(password);
            String id = ruolo == Autenticazione.Ruolo.CLIENTE ? Long.toString(CLIENTE) : "CF-TEST";
            return Optional.of(new Autenticazione.Identita(id, ruolo));
        });
        var risposta = mvc.perform(post(BASE + "/login").session(iniziale.sessione())
                        .param("username", EMAIL).param("password", materialeTest)
                        .param(iniziale.parametro(), iniziale.token()))
                .andExpect(redirectedUrl(BASE + "/index.html")).andReturn();
        assertThat(memoriaTemporanea.get()).containsOnly('\0');
        return csrf((MockHttpSession) risposta.getRequest().getSession(false));
    }

    private Accesso csrf(MockHttpSession sessione) throws Exception {
        var risposta = mvc.perform(get(API + "/csrf").session(sessione).accept(JSON_API))
                .andExpect(status().isOk()).andReturn();
        String json = risposta.getResponse().getContentAsString();
        return new Accesso(sessione, JsonPath.read(json, "$.meta.headerName"),
                JsonPath.read(json, "$.meta.parameterName"), JsonPath.read(json, "$.meta.token"));
    }

    private static Appuntamento confermato(LocalDateTime dataOra) {
        return new Appuntamento(ID, CLIENTE, SEDE, dataOra, null, StatoAppuntamento.CONFERMATO);
    }

    private static String prenota(String data, String ora) {
        return """
                {"data":{"type":"appuntamenti","attributes":{"sede":"Sede test","data":%s,"ora":%s}}}
                """.formatted(stringaJson(data), stringaJson(ora));
    }

    private static String stringaJson(String valore) {
        return valore == null ? "null" : "\"" + valore + "\"";
    }

    private static String aggiorna(long id, String attributi) {
        return """
                {"data":{"type":"appuntamenti","id":"%d","attributes":{%s}}}
                """.formatted(id, attributi);
    }

    private record Accesso(MockHttpSession sessione, String header, String parametro, String token) {
        MockHttpServletRequestBuilder usa(MockHttpServletRequestBuilder richiesta) {
            return richiesta.session(sessione).header(header, token).accept(JSON_API);
        }
    }
}
