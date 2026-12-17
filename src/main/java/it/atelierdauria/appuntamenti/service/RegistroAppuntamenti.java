package it.atelierdauria.appuntamenti.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class RegistroAppuntamenti {
    private static final Logger LOG = LoggerFactory.getLogger(RegistroAppuntamenti.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void registra(ModificaAppuntamento evento) {
        LOG.info("Appuntamento {} {}", evento.id(), evento.tipo());
    }
}
