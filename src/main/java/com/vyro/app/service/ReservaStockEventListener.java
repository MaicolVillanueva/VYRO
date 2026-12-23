package com.vyro.app.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ReservaStockEventListener {

    private static final Logger log = LoggerFactory.getLogger(ReservaStockEventListener.class);

    private final ReservaStockOutboxProcessor processor;

    public ReservaStockEventListener(ReservaStockOutboxProcessor processor) {
        this.processor = processor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInventarioIngresoConfirmado(InventarioIngresoConfirmadoEvent event) {
        if (event == null || event.outboxId() == null) {
            log.error("Evento de ingreso confirmado recibido sin outboxId; no se puede procesar de forma segura.");
            return;
        }
        try {
            processor.procesarOutbox(event.outboxId(), "AFTER_COMMIT");
        } catch (Exception e) {
            // El ingreso ya fue confirmado y el outbox quedo PENDIENTE/FALLIDO para recuperacion.
            log.error("Fallo procesando outbox {} tras commit (movimiento={}, variante={}, tipo={}). "
                            + "El ingreso ya fue aplicado; sera reintentado por recuperacion.",
                    event.outboxId(), event.movimientoId(), event.idVariante(), event.tipoMovimiento(), e);
        }
    }
}
