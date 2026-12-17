package it.atelierdauria.catalogo.service;

import it.atelierdauria.catalogo.CatalogoException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.Iterator;

/** Archivia le immagini del catalogo fuori dal repository e restituisce un riferimento pubblico. */
@Component
public class CatalogoImmaginiStorage {
    private static final long DIMENSIONE_MASSIMA = 5L * 1024 * 1024;
    private final Path directory;

    public CatalogoImmaginiStorage(@Value("${catalogo.immagini.directory:./uploads/catalogo}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public String salva(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw CatalogoException.richiestaNonValida("Seleziona un'immagine PNG o JPEG.");
        }
        if (file.getSize() > DIMENSIONE_MASSIMA) {
            throw CatalogoException.richiestaNonValida("L'immagine può avere una dimensione massima di 5 MB.");
        }
        String estensione = switch (file.getContentType() == null ? "" : file.getContentType().toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            default -> throw CatalogoException.richiestaNonValida("Sono supportate solo immagini PNG e JPEG.");
        };

        try (var input = file.getInputStream(); ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) {
                throw CatalogoException.richiestaNonValida("Il file selezionato non è un'immagine valida.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw CatalogoException.richiestaNonValida("Il file selezionato non è un'immagine valida.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                int larghezza = reader.getWidth(0);
                int altezza = reader.getHeight(0);
                if (larghezza < 1 || altezza < 1 || larghezza > 8000 || altezza > 8000
                        || (long) larghezza * altezza > 20_000_000L) {
                    throw CatalogoException.richiestaNonValida("L'immagine deve avere al massimo 8000 px per lato e 20 megapixel.");
                }
                BufferedImage immagine = reader.read(0);
                if (immagine == null) {
                    throw CatalogoException.richiestaNonValida("Il file selezionato non è un'immagine valida.");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new CatalogoException(HttpStatus.BAD_REQUEST, "Non è stato possibile leggere l'immagine.");
        }

        String nomeFile = UUID.randomUUID() + estensione;
        try {
            Files.createDirectories(directory);
            Path destinazione = directory.resolve(nomeFile).normalize();
            if (!destinazione.getParent().equals(directory)) {
                throw new IllegalStateException("Percorso immagine non valido.");
            }
            try (var input = file.getInputStream()) {
                Files.copy(input, destinazione);
            }
            return "/catalogo-images/" + nomeFile;
        } catch (IOException e) {
            throw new CatalogoException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Non è stato possibile salvare l'immagine del prodotto.");
        }
    }

    public Path directory() {
        return directory;
    }
}
