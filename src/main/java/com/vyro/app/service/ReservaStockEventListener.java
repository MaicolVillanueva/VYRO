package com.vyro.app.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ReservaStockEventListener {

    private static final Logger log = LoggerFactory.getLogger(ReservaStockEventListener.class);

    private final ReservaService reservaService;

    public ReservaStockEventListener(ReservaService reservaService) {
        this.reservaService = reservaService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInventarioIngresoConfirmado(InventarioIngresoConfirmadoEvent event) {
        try {
            reservaService.renovarReservasPendientesNuevaTx();
        } catch (Exception e) {
            // El ingreso ya fue confirmado; no se revierte. Se registra para retry manual.
            log.error("No se pudo renovar reservas pendientes tras ingreso confirmado (variante={}, tipo={}). "
                            + "El ingreso ya fue aplicado; reintentar manualmente desde Produccion > Pedidos.",
                    event != null ? event.idVariante() : null,
                    event != null ? event.tipoMovimiento() : null,
                    e);
        }
    }
}
