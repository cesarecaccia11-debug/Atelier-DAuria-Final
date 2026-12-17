package it.atelierdauria.vendita.integrazione;

import it.atelierdauria.vendita.Consegna;
import it.atelierdauria.vendita.dao.CheckoutDao;
import it.atelierdauria.vendita.dao.OrdiniDao;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Solo su SQL Server locale dedicato, con schema del progetto già installato. */
class CheckoutSqlServerIT {
    private JdbcTemplate db;
    private CheckoutDao checkout;
    private final List<Long> clienti = new ArrayList<>();
    private final List<Long> prodotti = new ArrayList<>();
    private final Consegna consegna = new Consegna("Test","Via Roma","7","84100","Salerno","SA","12345");

    @BeforeEach void prepara() {
        String porta = System.getProperty("vendite.test.port");
        Assumptions.assumeTrue(porta != null, "Richiede un SQL Server di test locale esplicitamente selezionato");
        int numeroPorta = Integer.parseInt(porta);
        String url = "jdbc:sqlserver://localhost:"+numeroPorta+";databaseName=AtelierDAuriaTest;encrypt=true;trustServerCertificate=true";
        db = new JdbcTemplate(new DriverManagerDataSource(url,System.getenv("VENDITE_TEST_USER"),System.getenv("VENDITE_TEST_PASSWORD")));
        assertEquals("AtelierDAuriaTest",db.queryForObject("SELECT DB_NAME()",String.class));
        checkout = new CheckoutDao(db);
    }
    long cliente() {
        long id = db.queryForObject("""
                SET NOCOUNT ON;
                INSERT INTO dbo.UtenteRegistrato(Email,Nome,Cognome,PasswordHash,DataDiNascita,Indirizzo,PrefissoTelefonico,Telefono)
                VALUES (?,?,?,?,?,?,?,?);
                SELECT CONVERT(bigint,SCOPE_IDENTITY())
                """, Long.class,
                UUID.randomUUID()+"@example.test","Cliente","Test","$argon2id$fixture","20000101","Via Roma","+39","12345");
        clienti.add(id);
        db.update("INSERT INTO dbo.Carrello(IdCliente) VALUES (?)",id);
        return id;
    }
    long variante(int stock) {
        long prodotto = db.queryForObject("""
                INSERT INTO dbo.Prodotto(Tipo,Nome,Prezzo) OUTPUT inserted.IdProdotto VALUES ('ACCESSORIO','Test vendita',10.1234)
                """,Long.class);
        prodotti.add(prodotto);
        db.update("INSERT INTO dbo.Accessorio(IdProdotto) VALUES (?)",prodotto);
        return db.queryForObject("""
                INSERT INTO dbo.VarianteProdotto(IdProdotto,Taglia,QuantitaDisponibile)
                OUTPUT inserted.IdVariante VALUES (?,'UNICA',?)
                """,Long.class,prodotto,stock);
    }
    void aggiungi(long cliente,long variante,int q) {
        db.update("INSERT INTO dbo.RigaCarrello(IdCliente,IdVariante,Quantita) VALUES (?,?,?)",cliente,variante,q);
    }
    @AfterEach void pulisciFixture() {
        for (long id : clienti) {
            db.update("DELETE r FROM dbo.RigaOrdine r JOIN dbo.Ordine o ON o.IdOrdine=r.IdOrdine WHERE o.IdCliente=?",id);
            db.update("DELETE FROM dbo.Ordine WHERE IdCliente=?",id);
            db.update("DELETE FROM dbo.RigaCarrello WHERE IdCliente=?",id);
            db.update("DELETE FROM dbo.Carrello WHERE IdCliente=?",id);
            db.update("DELETE FROM dbo.UtenteRegistrato WHERE IdCliente=?",id);
        }
        for (long id : prodotti) {
            db.update("DELETE FROM dbo.VarianteProdotto WHERE IdProdotto=?",id);
            db.update("DELETE FROM dbo.Accessorio WHERE IdProdotto=?",id);
            db.update("DELETE FROM dbo.Prodotto WHERE IdProdotto=?",id);
        }
    }
    @Test void tc31_6_piuRighePrezziStorici() {
        long cliente=cliente(), prima=variante(3), seconda=variante(1);
        aggiungi(cliente,prima,2);
        aggiungi(cliente,seconda,1);
        var esito=checkout.inoltra(cliente,consegna);
        assertNotNull(esito.ordine());
        db.update("UPDATE dbo.Prodotto SET Prezzo=99 WHERE IdProdotto=?",prodotti.getFirst());
        var dettaglio=new OrdiniDao(db).dettaglio(esito.ordine(),cliente).orElseThrow();
        assertEquals(2,dettaglio.righe().size());
        assertEquals(new BigDecimal("30.3702"),dettaglio.ordine().importo());
        assertTrue(dettaglio.righe().stream().allMatch(r->r.prezzoAcquisto().equals(new BigDecimal("10.1234"))));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dbo.RigaCarrello WHERE IdCliente=?",Integer.class,cliente));
    }
    @Test void tc31_4_unaRigaIndisponibileLasciaIntattoIlCarrello() {
        long cliente = cliente();
        long disponibile = variante(1);
        long esaurita = variante(0);
        aggiungi(cliente, disponibile, 1);
        aggiungi(cliente, esaurita, 1);

        var esito = checkout.inoltra(cliente, consegna);

        assertNull(esito.ordine());
        assertEquals(esaurita, esito.variante());
        assertEquals(0, esito.disponibili());
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM dbo.Ordine WHERE IdCliente=?", Integer.class, cliente));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM dbo.RigaCarrello WHERE IdCliente=?", Integer.class, cliente));
        assertEquals(1, db.queryForObject("SELECT QuantitaDisponibile FROM dbo.VarianteProdotto WHERE IdVariante=?",
                Integer.class, disponibile));
    }
    @Test void tc31_4_5_ultimaUnita() throws Exception {
        long a=cliente(), b=cliente(), variante=variante(1);
        aggiungi(a,variante,1);
        aggiungi(b,variante,1);
        var via = new CyclicBarrier(2);
        try (var pool=Executors.newFixedThreadPool(2)) {
            var primo=pool.submit(()->{via.await(10,TimeUnit.SECONDS);return checkout.inoltra(a,consegna);});
            var secondo=pool.submit(()->{via.await(10,TimeUnit.SECONDS);return checkout.inoltra(b,consegna);});
            var x=primo.get(45,TimeUnit.SECONDS);
            var y=secondo.get(45,TimeUnit.SECONDS);
            assertNotEquals(x.ordine()==null,y.ordine()==null);
            var rifiutato=x.ordine()==null ? x : y;
            assertEquals(variante,rifiutato.variante());
            assertEquals(0,rifiutato.disponibili());
            long perdente=x.ordine()==null ? a : b;
            assertEquals(1,db.queryForObject("SELECT Quantita FROM dbo.RigaCarrello WHERE IdCliente=? AND IdVariante=?",
                    Integer.class,perdente,variante));
            assertEquals(0,db.queryForObject("SELECT QuantitaDisponibile FROM dbo.VarianteProdotto WHERE IdVariante=?",Integer.class,variante));
            assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM dbo.Ordine WHERE IdCliente IN (?,?)",Integer.class,a,b));
        }
    }
}
