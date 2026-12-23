package com.vyro.app.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservaStockOutboxScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservaStockOutboxScheduler.class);
    private final ReservaStockOutboxProcessor processor;

    public ReservaStockOutboxScheduler(ReservaStockOutboxProcessor processor) {
        this.processor = processor;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 15000)
    public void recuperarPendientes() {
        try {
            int procesados = processor.procesarPendientes("SCHEDULER");
            if (procesados > 0) {
                log.info("Recuperacion outbox reservas: {} evento(s) reclamados para procesamiento", procesados);
            }
        } catch (Exception e) {
            log.error("Error en recuperacion periodica de outbox de reservas", e);
        }
    }
}
