package it.atelierdauria.vendita.sistema;

import com.jayway.jsonpath.JsonPath;
import it.atelierdauria.utenti.dao.UtenteRegistratoDao;
import it.atelierdauria.utenti.service.Autenticazione;
import it.atelierdauria.utenti.service.CredenzialeAccount;
import it.atelierdauria.utenti.service.ProfiloCliente;
import it.atelierdauria.catalogo.Taglia;
import it.atelierdauria.vendita.Carrello;
import it.atelierdauria.vendita.Ordine;
import it.atelierdauria.vendita.StatoOrdine;
import it.atelierdauria.vendita.dao.CarrelloDao;
import it.atelierdauria.vendita.dao.CheckoutDao;
import it.atelierdauria.vendita.dao.OrdiniDao;

import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.*;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "AZURE_SQL_HOST=test.invalid","AZURE_SQL_DATABASE=test","AZURE_SQL_USERNAME=","AZURE_SQL_PASSWORD=",
        "spring.sql.init.mode=never", "server.servlet.session.cookie.secure=false"})
class VenditeHttpTest {
    private static final String JSON_API = "application/vnd.api+json";
    @LocalServerPort int porta;
    @MockitoBean UtenteRegistratoDao utentiDao;
    @MockitoBean CarrelloDao carrelloDao;
    @MockitoBean CheckoutDao checkoutDao;
    @MockitoBean OrdiniDao ordiniDao;
    @MockitoBean PlatformTransactionManager transazioni;
    @Autowired PasswordEncoder encoder;

    private HttpResponse<String> richiesta(String percorso, String metodo) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://localhost:"+porta+percorso))
                .method(metodo,HttpRequest.BodyPublishers.noBody()).build();
        return HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.ofString());
    }
    @Test void paginaCarrelloPubblicata() throws Exception {
        var risposta=richiesta("/vendite/index.html","GET");
        assertEquals(200,risposta.statusCode());
        assertTrue(risposta.body().contains("checkout.html"));
        assertTrue(risposta.body().contains("id=\"carrello-pieno\" aria-label=\"Articoli nel carrello\" hidden"));
        assertEquals(401,richiesta("/api/vendite/carrello","GET").statusCode());
    }

    @Test void fotografieDemoEServiziSonoServitiViaHttp() throws Exception {
        assertTrue(richiesta("/", "GET").body().contains("mailto:atelierdauria@gmail.com"));
        for (String nome : new String[]{"hero", "ambra", "perla", "nera", "seta"}) {
            var risposta = richiesta("/images/atelier/" + nome + ".jpg", "GET");
            assertEquals(200, risposta.statusCode());
            assertTrue(risposta.headers().firstValue("Content-Type").orElse("").startsWith("image/jpeg"));
        }
    }
    @Test void storicoRichiedeLogin() throws Exception {
        assertEquals(401,richiesta("/api/vendite/ordini","GET").statusCode());
    }
    @Test void scritturaSenzaHeaderRespinta() throws Exception {
        assertEquals(403,richiesta("/api/vendite/carrello/1","DELETE").statusCode());
    }

    @Test void registrazioneLoginLogoutESessioneSuHttpConPersistenzaSimulata() throws Exception {
        String email = "prova@example.invalid";
        String password = "Demo!7" + UUID.randomUUID();
        var hash = new AtomicReference<String>();
        when(utentiDao.emailInUso(email)).thenAnswer(invocazione -> hash.get() != null);
        when(utentiDao.creaCliente(any(), startsWith("$argon2id$"))).thenAnswer(invocazione -> {
            hash.set(invocazione.getArgument(1));
            return "47";
        });
        when(utentiDao.trovaCredenziale(email)).thenAnswer(invocazione -> Optional.of(
                new CredenzialeAccount("47", hash.get(), Autenticazione.Ruolo.CLIENTE, true)));
        when(utentiDao.identitaAttiva("47", Autenticazione.Ruolo.CLIENTE)).thenReturn(true);
        when(utentiDao.trovaProfilo("47")).thenReturn(Optional.of(new ProfiloCliente(
                "47", email, "Nome", "Cognome", LocalDate.of(2000, 1, 1), "Via Test", "+39", "12345")));

        var browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        String registrazione = """
                {"data":{"type":"registrazioni","attributes":{"email":"%s","nome":"Nome","cognome":"Cognome",
                "dataDiNascita":"2000-01-01","indirizzo":"Via Test","prefissoTelefonico":"+39","telefono":"12345",
                "password":"%s","confermaPassword":"%s"}}}
                """.formatted(email, password, password);
        assertEquals(201, postUtenti(browser, "registrazione", registrazione).statusCode());
        var profilo = getUtenti(browser, "me");
        assertEquals(200, profilo.statusCode());
        assertEquals("47", JsonPath.read(profilo.body(), "$.data.id"));
        assertEquals(409, postUtenti(browser, "registrazione", registrazione).statusCode());
        assertEquals(204, postUtenti(browser, "logout", "").statusCode());
        assertEquals(401, getUtenti(browser, "me").statusCode());

        String login = """
                {"data":{"type":"credenziali","attributes":{"email":"%s","password":"%s"}}}
                """.formatted(email, password);
        assertEquals(200, postUtenti(browser, "login", login).statusCode());
        assertEquals(200, getUtenti(browser, "me").statusCode());
    }

    @Test void carrelliIsolatiECheckoutSuHttpConPersistenzaSimulata() throws Exception {
        String materiale = "Demo!7" + UUID.randomUUID();
        String hash = encoder.encode(materiale);
        var primo = cliente(47, hash, materiale);
        var secondo = cliente(48, hash, materiale);
        when(transazioni.getTransaction(any())).thenAnswer(chiamata -> new SimpleTransactionStatus());
        var pezzi = new AtomicInteger();
        var variante = new Carrello.Variante("demo-M", "Ambra", Taglia.M, new BigDecimal("279.00"),
                "/images/atelier/ambra.jpg");
        when(carrelloDao.righe(47)).thenAnswer(invocazione ->
                pezzi.get() == 0 ? List.of() : List.of(new Carrello.Riga(variante, pezzi.get())));
        when(carrelloDao.disponibilita("demo-M")).thenReturn(2);
        when(carrelloDao.quantita(47, "demo-M")).thenAnswer(invocazione -> pezzi.get());
        doAnswer(invocazione -> { pezzi.set(invocazione.getArgument(2)); return null; })
                .when(carrelloDao).inserisci(eq(47L), eq("demo-M"), anyInt());
        when(carrelloDao.rimuovi(47, "demo-M")).thenAnswer(invocazione -> pezzi.getAndSet(0) > 0 ? 1 : 0);

        assertEquals(200, vendite(primo, "carrello/demo-M?quantita=1", "POST", "").statusCode());
        assertEquals("/images/atelier/ambra.jpg", JsonPath.read(
                vendite(primo, "carrello", "GET", "").body(), "$.righe[0].variante.immagine"));
        assertEquals(409, vendite(primo, "carrello/demo-M?quantita=2", "POST", "").statusCode());
        assertEquals(404, vendite(secondo, "carrello/demo-M", "DELETE", "").statusCode());
        assertEquals(200, vendite(primo, "carrello/demo-M", "DELETE", "").statusCode());
        assertEquals(0, pezzi.get());
        assertEquals(200, vendite(primo, "carrello/demo-M?quantita=2", "POST", "").statusCode());

        var ordine = new Ordine("72", "Cliente di prova", Instant.EPOCH, new BigDecimal("558.00"), StatoOrdine.CREATO);
        when(checkoutDao.inoltra(eq(47L), any())).thenAnswer(invocazione -> {
            assertEquals(2, pezzi.getAndSet(0));
            when(ordiniDao.delCliente(47)).thenReturn(List.of(ordine));
            return new CheckoutDao.Esito(72L, null, null);
        });
        var checkout = vendite(primo, "checkout", "POST", """
                {"destinatario":"Cliente","indirizzo":"Via Test","numeroCivico":"1","cap":"80000",
                 "comune":"Test","provincia":"NA","telefono":"123456789"}
                """);
        assertEquals(201, checkout.statusCode());
        assertEquals("72", JsonPath.read(checkout.body(), "$.idOrdine"));
        assertEquals("72", JsonPath.read(vendite(primo, "ordini", "GET", "").body(), "$[0].idOrdine"));
        var consegna = new it.atelierdauria.vendita.Consegna("Cliente", "Via Test", "1", "80000",
                "Test", "NA", "123456789");
        when(ordiniDao.dettaglio(72, 47L)).thenReturn(Optional.of(new Ordine.Dettaglio(ordine, consegna,
                List.of(new Ordine.Riga("Ambra", Taglia.M, 2, new BigDecimal("279.00"))))));
        var dettaglio = vendite(primo, "ordini/72", "GET", "");
        assertEquals(200, dettaglio.statusCode());
        assertEquals("72", JsonPath.read(dettaglio.body(), "$.ordine.idOrdine"));
        assertEquals("Ambra", JsonPath.read(dettaglio.body(), "$.righe[0].prodotto"));
        assertEquals(404, vendite(secondo, "ordini/72", "GET", "").statusCode());
        assertEquals(403, vendite(primo, "admin/ordini/72", "GET", "").statusCode());
        assertEquals(403, vendite(primo, "admin/ordini", "GET", "").statusCode());
    }

    private HttpClient cliente(long id, String hash, String password) throws Exception {
        String email = id + "@example.invalid";
        when(utentiDao.trovaCredenziale(email)).thenReturn(Optional.of(
                new CredenzialeAccount(Long.toString(id), hash, Autenticazione.Ruolo.CLIENTE, true)));
        when(utentiDao.identitaAttiva(Long.toString(id), Autenticazione.Ruolo.CLIENTE)).thenReturn(true);
        var browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        assertEquals(200, postUtenti(browser, "login", """
                {"data":{"type":"credenziali","attributes":{"email":"%s","password":"%s"}}}
                """.formatted(email, password)).statusCode());
        return browser;
    }

    private HttpResponse<String> vendite(HttpClient browser, String percorso, String metodo, String corpo) throws Exception {
        var richiesta = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/vendite/" + percorso));
        if (!"GET".equals(metodo)) {
            String csrf = JsonPath.read(getUtenti(browser, "csrf").body(), "$.data.attributes.token");
            richiesta.header("X-XSRF-TOKEN", csrf).header("X-Atelier-Vendite", "1")
                    .header("Content-Type", "application/json");
        }
        return browser.send(richiesta.method(metodo, HttpRequest.BodyPublishers.ofString(corpo)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getUtenti(HttpClient client, String percorso) throws Exception {
        return client.send(utenti(percorso).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postUtenti(HttpClient client, String percorso, String corpo) throws Exception {
        String csrf = JsonPath.read(getUtenti(client, "csrf").body(), "$.data.attributes.token");
        var richiesta = utenti(percorso).header("Content-Type", JSON_API)
                .header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(corpo)).build();
        return client.send(richiesta, HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder utenti(String percorso) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/utenti/" + percorso))
                .header("Accept", JSON_API);
    }
}
