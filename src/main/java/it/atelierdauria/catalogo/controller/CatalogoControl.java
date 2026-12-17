package it.atelierdauria.catalogo.controller;

import it.atelierdauria.catalogo.ProdottoCatalogo;
import it.atelierdauria.catalogo.ProdottoInput;
import it.atelierdauria.catalogo.service.CatalogoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Client del Protection Proxy ed endpoint REST del catalogo. */
@RestController
@RequestMapping("/api")
public class CatalogoControl {
    private final CatalogoService catalogo;

    public CatalogoControl(CatalogoService catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping("/catalogo")
    public List<ProdottoCatalogo> cerca(@RequestParam(defaultValue = "") String q) {
        return catalogo.cerca(q);
    }

    @GetMapping("/catalogo/{idProdotto}")
    public ProdottoCatalogo dettagli(@PathVariable String idProdotto) {
        return catalogo.dettagli(idProdotto).orElseThrow(it.atelierdauria.catalogo.CatalogoException::nonTrovato);
    }

    @GetMapping("/admin/catalogo")
    public List<ProdottoCatalogo> cercaAmministrazione(@RequestParam(defaultValue = "") String q) {
        return catalogo.cercaPerAmministrazione(q);
    }

    @GetMapping("/admin/catalogo/{idProdotto}")
    public ProdottoCatalogo dettagliAmministrazione(@PathVariable String idProdotto) {
        return catalogo.dettagliPerAmministrazione(idProdotto)
                .orElseThrow(it.atelierdauria.catalogo.CatalogoException::nonTrovato);
    }

    @PostMapping("/admin/catalogo")
    public ResponseEntity<ProdottoCatalogo> inserisci(@RequestBody ProdottoInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogo.inserisci(input));
    }

    @PostMapping(value = "/admin/catalogo/immagine", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RiferimentoImmagine caricaImmagine(@RequestPart("file") MultipartFile file) {
        return new RiferimentoImmagine(catalogo.caricaImmagine(file));
    }

    @PutMapping("/admin/catalogo/{idProdotto}")
    public ProdottoCatalogo modifica(@PathVariable String idProdotto, @RequestBody ProdottoInput input) {
        return catalogo.modifica(idProdotto, input);
    }

    @DeleteMapping("/admin/catalogo/{idProdotto}")
    public ResponseEntity<Void> disattiva(@PathVariable String idProdotto) {
        catalogo.disattiva(idProdotto);
        return ResponseEntity.noContent().build();
    }

    public record RiferimentoImmagine(String immagine) {}
}
