package it.atelierdauria.vendita;

/** Codici persistiti in Ordine.Stato. */
public enum StatoOrdine {
    CREATO,
    IN_ATTESA_DI_CONFERMA,
    CONFERMATO,
    IN_SPEDIZIONE,
    CHIUSO
}
