package it.atelierdauria.vendita;

import it.atelierdauria.vendita.service.ProblemaVendita;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

public record Consegna(String destinatario, String indirizzo, String numeroCivico, String cap,
                       String comune, String provincia, String telefono) {
    public Consegna {
        destinatario = campo(destinatario, 100, "Destinatario");
        indirizzo = campo(indirizzo, 255, "Indirizzo");
        numeroCivico = campo(numeroCivico, 20, "Numero civico");
        cap = campo(cap, 16, "CAP");
        comune = campo(comune, 100, "Comune");
        provincia = campo(provincia, 100, "Provincia");
        telefono = campo(telefono, 30, "Telefono");
    }
    private static String campo(String valore, int limite, String nome) {
        if (valore == null || valore.isBlank() || valore.strip().length() > limite)
            throw new ProblemaVendita(BAD_REQUEST, nome + ": campo obbligatorio, massimo " + limite + " caratteri.");
        return valore.strip();
    }
}
