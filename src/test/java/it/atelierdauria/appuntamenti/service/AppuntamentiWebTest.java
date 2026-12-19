package it.atelierdauria.appuntamenti.service;

import com.jayway.jsonpath.JsonPath;
import it.atelierdauria.appuntamenti.Appuntamento;
import it.atelierdauria.appuntamenti.StatoAppuntamento;
import it.atelierdauria.appuntamenti.dao.AppuntamentoDao;
import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.TipoProdotto;
import it.atelierdauria.catalogo.dao.CatalogoDao;
import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import it.atelierdauria.utenti.service.Autenticazione;
import it.atelierdauria.utenti.service.CredenzialeAccount;
import it.atelierdauria.utenti.service.ProfiloCliente;
import it.atelierdauria.vendita.dao.OrdiniDao;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLTransientConnectionException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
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
    private static final String UTENTI = "/api/utenti";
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
    @Autowired PasswordEncoder encoder;
    @MockitoBean UtenteRegistratoDao utentiDao;
    @MockitoBean CatalogoDao catalogoDao;
    @MockitoBean OrdiniDao ordiniDao;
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
        mvc.perform(get(BASE + "/").accept("text/html")).andExpect(redirectedUrl("/account.html"));
        mvc.perform(get(BASE + "/index.html").accept("text/html"))
                .andExpect(redirectedUrl("/account.html"));
        mvc.perform(get(BASE + "/login.html")).andExpect(redirectedUrl("/account.html"))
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
        mvc.perform(get(API + "/disponibilita").session(accesso.sessione())
                        .param("data", DATA.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.attributes.orari").isArray())
                .andExpect(jsonPath("$.data.attributes.sede").value(SEDE))
                .andExpect(jsonPath("$.data.attributes.orari.length()").value(1))
                .andExpect(jsonPath("$.data.attributes.orari[0]").value("10:30:00"));
        mvc.perform(get(API + "/disponibilita").session(accesso.sessione()).param("data", "2099-01-12"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.attributes.orari").isEmpty());
    }

    @Test
    void laFasciaECondivisaTraClientiERitornaLiberaDopoLAnnullamento() throws Exception {
        var primo = accedi(Autenticazione.Ruolo.CLIENTE);
        long secondoId = CLIENTE + 1;
        var secondo = accedi(Autenticazione.Ruolo.CLIENTE, "secondo@example.invalid", Long.toString(secondoId));
        var occupata = new AtomicBoolean();
        when(dao.orariOccupati(SEDE, DATA)).thenAnswer(lettura -> occupata.get() ? Set.of(ORA) : Set.of());
        when(dao.inserisci(CLIENTE, SEDE, FASCIA, null)).thenAnswer(inserimento -> {
            occupata.set(true);
            return Optional.of(confermato(FASCIA));
        });
        when(dao.inserisci(secondoId, SEDE, FASCIA, null)).thenThrow(new DuplicateKeyException("fascia"));
        when(dao.annulla(ID, CLIENTE)).thenAnswer(annullamento -> {
            occupata.set(false);
            return Optional.of(new Appuntamento(ID, CLIENTE, SEDE, FASCIA, null, StatoAppuntamento.ANNULLATO));
        });

        var disponibilita = get(API + "/disponibilita").session(secondo.sessione()).param("data", DATA.toString());
        mvc.perform(disponibilita).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attributes.orari[0]").value("10:00:00"));
        String richiesta = prenota(DATA.toString(), ORA.toString());
        mvc.perform(primo.usa(post(API + "/prenotazioni")).contentType(JSON_API).content(richiesta))
                .andExpect(status().isCreated());
        mvc.perform(disponibilita).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attributes.orari[0]").value("10:30:00"))
                .andExpect(jsonPath("$.data.attributes.occupati[0]").value("10:00:00"));
        mvc.perform(secondo.usa(post(API + "/prenotazioni")).contentType(JSON_API).content(richiesta))
                .andExpect(status().isConflict());
        mvc.perform(primo.usa(patch(API + "/prenotazioni/" + ID)).contentType(JSON_API)
                        .content(aggiorna(ID, "\"stato\":\"ANNULLATO\"")))
                .andExpect(status().isOk());
        mvc.perform(disponibilita).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attributes.orari[0]").value("10:00:00"))
                .andExpect(jsonPath("$.data.attributes.occupati").isEmpty());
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
        mvc.perform(accesso.usa(post(UTENTI + "/logout"))).andExpect(status().isNoContent());
        assertThat(accesso.sessione().isInvalid()).isTrue();
        mvc.perform(get(UTENTI + "/me")).andExpect(status().isUnauthorized());
        mvc.perform(get(API + "/prenotazioni")).andExpect(status().isUnauthorized());
    }

    @Test
    void registrazioneCreaUnaSessioneClienteChePersisteTraLePagine() throws Exception {
        var iniziale = csrf(new MockHttpSession());
        String materialeTest = "Demo!7" + UUID.randomUUID();
        when(utentiDao.creaCliente(any(), startsWith("$argon2id$"))).thenReturn(Long.toString(CLIENTE));
        preparaCliente();
        var risposta = mvc.perform(iniziale.usa(post(UTENTI + "/registrazione")).contentType(JSON_API).content("""
                {"data":{"type":"registrazioni","attributes":{
                  "email":"%s","password":"%s","confermaPassword":"%s","ruolo":"AMMINISTRATORE",
                  "nome":"Persona","cognome":"Test","dataDiNascita":"1990-01-01",
                  "indirizzo":"Via Test","prefissoTelefonico":"+39","telefono":"0123456789"
                }}}
                """.formatted(EMAIL, materialeTest, materialeTest)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.attributes.ruolo").value("CLIENTE"))
                .andReturn();
        var sessione = (MockHttpSession) risposta.getRequest().getSession(false);
        mvc.perform(get(UTENTI + "/me").session(sessione)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attributes.nome").value("Persona"));
        mvc.perform(get(API + "/sessione").session(sessione)).andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.ruolo").value("CLIENTE"));
        mvc.perform(get("/api/vendite/ordini").session(sessione)).andExpect(status().isOk());
        verify(ordiniDao).delCliente(CLIENTE);
    }

    @Test
    void ruoliProteggonoLeRotteAmministrativeEIlCatalogoRimanePubblico() throws Exception {
        var cliente = accedi(Autenticazione.Ruolo.CLIENTE);
        var admin = accedi(Autenticazione.Ruolo.AMMINISTRATORE);
        for (String percorso : List.of("/admin.html", "/api/admin/catalogo", "/api/vendite/admin/ordini",
                API + "/agenda")) {
            mvc.perform(get(percorso)).andExpect(status().isUnauthorized());
            mvc.perform(get(percorso).session(cliente.sessione())).andExpect(status().isForbidden());
            mvc.perform(get(percorso).session(admin.sessione())).andExpect(status().isOk());
        }
        mvc.perform(admin.usa(put(UTENTI + "/me"))).andExpect(status().isForbidden());
        mvc.perform(cliente.usa(delete("/api/admin/catalogo/prova-1"))).andExpect(status().isForbidden());
        when(catalogoDao.disattiva("prova-1")).thenReturn(true);
        mvc.perform(admin.usa(delete("/api/admin/catalogo/prova-1"))).andExpect(status().isNoContent());
        verify(catalogoDao).disattiva("prova-1");
        mvc.perform(get(UTENTI + "/me").session(admin.sessione())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attributes.ruolo").value("AMMINISTRATORE"));
        mvc.perform(get("/index.html")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"link-admin\" href=\"/admin.html\" hidden")))
                .andExpect(content().string(containsString("href=\"/vendite/ordini.html\"")));
        var prodotto = new ProdottoCatalogo("prova-1", TipoProdotto.ACCESSORIO, "Prodotto di prova", null,
                null, null, null, BigDecimal.TEN, true, null, null, "Borsa", List.of(), 0);
        when(catalogoDao.cerca("", false)).thenReturn(List.of(prodotto));
        when(catalogoDao.dettagli("prova-1", false)).thenReturn(Optional.of(prodotto));
        mvc.perform(get("/api/catalogo")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idProdotto").value("prova-1"));
        mvc.perform(get("/api/catalogo/prova-1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Prodotto di prova"))
                .andExpect(jsonPath("$.tipoAccessorio").value("Borsa"));
        mvc.perform(get("/prodotto.html").param("id", "prova-1")).andExpect(status().isOk());
        verify(catalogoDao).cerca("", false);
        verify(catalogoDao).cerca("", true);
        mvc.perform(csrf(new MockHttpSession()).usa(post("/api/vendite/checkout")))
                .andExpect(status().isUnauthorized());
    }

    private Accesso accedi(Autenticazione.Ruolo ruolo) throws Exception {
        String id = ruolo == Autenticazione.Ruolo.CLIENTE ? Long.toString(CLIENTE) : "CF-TEST";
        return accedi(ruolo, EMAIL, id);
    }

    private Accesso accedi(Autenticazione.Ruolo ruolo, String email, String id) throws Exception {
        var iniziale = csrf(new MockHttpSession());
        String materialeTest = UUID.randomUUID().toString();
        when(utentiDao.trovaCredenziale(email)).thenReturn(Optional.of(
                new CredenzialeAccount(id, encoder.encode(materialeTest), ruolo, true)));
        when(utentiDao.identitaAttiva(id, ruolo)).thenReturn(true);
        var risposta = mvc.perform(iniziale.usa(post(UTENTI + "/login")).contentType(JSON_API).content("""
                {"data":{"type":"credenziali","attributes":{"email":"%s","password":"%s"}}}
                """.formatted(email, materialeTest)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.attributes.ruolo").value(ruolo.name()))
                .andReturn();
        return csrf((MockHttpSession) risposta.getRequest().getSession(false));
    }

    private void preparaCliente() {
        String id = Long.toString(CLIENTE);
        when(utentiDao.identitaAttiva(id, Autenticazione.Ruolo.CLIENTE)).thenReturn(true);
        when(utentiDao.trovaProfilo(id)).thenReturn(Optional.of(new ProfiloCliente(
                id, EMAIL, "Persona", "Test", LocalDate.of(1990, 1, 1), "Via Test", "+39", "0123456789")));
    }

    private Accesso csrf(MockHttpSession sessione) throws Exception {
        var risposta = mvc.perform(get(UTENTI + "/csrf").session(sessione).accept(JSON_API))
                .andExpect(status().isOk()).andReturn();
        String json = risposta.getResponse().getContentAsString();
        return new Accesso(sessione, risposta.getResponse().getCookie("XSRF-TOKEN"),
                JsonPath.read(json, "$.data.attributes.token"));
    }

    private static Appuntamento confermato(LocalDateTime dataOra) {
        return new Appuntamento(ID, CLIENTE, SEDE, dataOra, null, StatoAppuntamento.CONFERMATO);
    }

    private static String prenota(String data, String ora) {
        return """
                {"data":{"type":"appuntamenti","attributes":{"data":%s,"ora":%s}}}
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

    private record Accesso(MockHttpSession sessione, Cookie cookie, String token) {
        MockHttpServletRequestBuilder usa(MockHttpServletRequestBuilder richiesta) {
            return richiesta.session(sessione).cookie(cookie).header("X-XSRF-TOKEN", token).accept(JSON_API);
        }
    }
}
