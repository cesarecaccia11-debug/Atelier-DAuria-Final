package it.atelierdauria.vendita.sistema;

import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "AZURE_SQL_HOST=test.invalid","AZURE_SQL_DATABASE=test","AZURE_SQL_USERNAME=","AZURE_SQL_PASSWORD=",
        "spring.sql.init.mode=never"})
class VenditeHttpTest {
    @LocalServerPort int porta;
    private HttpResponse<String> richiesta(String percorso, String metodo) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://localhost:"+porta+percorso))
                .method(metodo,HttpRequest.BodyPublishers.noBody()).build();
        return HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.ofString());
    }
    @Test void paginaCarrelloPubblicata() throws Exception {
        var risposta=richiesta("/vendite/index.html","GET");
        assertEquals(200,risposta.statusCode());
        assertTrue(risposta.body().contains("checkout.html"));
    }
    @Test void storicoRichiedeLogin() throws Exception {
        assertEquals(401,richiesta("/api/vendite/ordini","GET").statusCode());
    }
    @Test void scritturaSenzaHeaderRespinta() throws Exception {
        assertEquals(403,richiesta("/api/vendite/carrello/1","DELETE").statusCode());
    }
}
