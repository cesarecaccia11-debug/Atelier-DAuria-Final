package it.atelierdauria.catalogo.service;

import it.atelierdauria.catalogo.CatalogoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogoImmaginiStorageTest {
    @TempDir
    Path directory;

    @Test
    void salvaUnPngValidoERestituisceUnRiferimentoUsabile() throws Exception {
        CatalogoImmaginiStorage storage = new CatalogoImmaginiStorage(directory.toString());
        MockMultipartFile file = new MockMultipartFile("file", "copertina.png", "image/png", pngTest());

        String riferimento = storage.salva(file);

        assertTrue(riferimento.matches("/catalogo-images/[0-9a-f-]{36}\\.png"));
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
        assertTrue(Files.size(directory.resolve(riferimento.substring(riferimento.lastIndexOf('/') + 1))) > 0);
    }

    @Test
    void rifiutaUnFormatoNonSupportato() {
        CatalogoImmaginiStorage storage = new CatalogoImmaginiStorage(directory.toString());
        MockMultipartFile file = new MockMultipartFile("file", "copertina.svg", "image/svg+xml", "<svg/>".getBytes());
        assertThrows(CatalogoException.class, () -> storage.salva(file));
    }

    @Test
    void rifiutaUnFileCheNonContieneUnImmagineValida() {
        CatalogoImmaginiStorage storage = new CatalogoImmaginiStorage(directory.toString());
        MockMultipartFile file = new MockMultipartFile("file", "falso.png", "image/png", "non è un'immagine".getBytes());
        assertThrows(CatalogoException.class, () -> storage.salva(file));
    }

    private static byte[] pngTest() throws Exception {
        BufferedImage immagine = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(immagine, "png", output);
        return output.toByteArray();
    }
}
