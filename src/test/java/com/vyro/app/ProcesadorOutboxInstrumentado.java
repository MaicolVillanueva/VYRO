package com.vyro.app;

import com.vyro.app.repository.OutboxReservaStockRepository;
import com.vyro.app.repository.PedidoRepository;
import com.vyro.app.service.ReservaPedidoRenovador;
import com.vyro.app.service.ReservaStockOutboxProcessor;
import com.vyro.app.service.ReservaStockOutboxTxService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Procesador de pruebas: expone observacion del heartbeat (evaluaciones / skips por fila protegida)
 * sin alterar la logica productiva.
 */
public class ProcesadorOutboxInstrumentado extends ReservaStockOutboxProcessor {

    public record HeartbeatEvento(Long outboxId, String claimToken, boolean filaProtegida, boolean leaseRenovado) {}

    public volatile Consumer<HeartbeatEvento> onHeartbeat;
    public final AtomicInteger evaluacionesTotales = new AtomicInteger();
    public final AtomicInteger evaluacionesProtegidas = new AtomicInteger();

    public ProcesadorOutboxInstrumentado(OutboxReservaStockRepository outboxRepo,
                                         ReservaStockOutboxTxService txService,
                                         ReservaPedidoRenovador pedidoRenovador,
                                         PedidoRepository pedidoRepo) {
        super(outboxRepo, txService, pedidoRenovador, pedidoRepo);
    }

    @Override
    protected void observarHeartbeat(Long outboxId, String claimToken, boolean filaProtegida, boolean leaseRenovado) {
        evaluacionesTotales.incrementAndGet();
        if (filaProtegida) {
            evaluacionesProtegidas.incrementAndGet();
        }
        Consumer<HeartbeatEvento> hook = onHeartbeat;
        if (hook != null) {
            hook.accept(new HeartbeatEvento(outboxId, claimToken, filaProtegida, leaseRenovado));
        }
    }

    public void limpiar() {
        onHeartbeat = null;
        evaluacionesTotales.set(0);
        evaluacionesProtegidas.set(0);
    }

    @TestConfiguration
    public static class Config {
        @Bean
        @Primary
        public ProcesadorOutboxInstrumentado procesadorOutboxInstrumentado(OutboxReservaStockRepository outboxRepo,
                                                                           ReservaStockOutboxTxService txService,
                                                                           ReservaPedidoRenovador pedidoRenovador,
                                                                           PedidoRepository pedidoRepo) {
            return new ProcesadorOutboxInstrumentado(outboxRepo, txService, pedidoRenovador, pedidoRepo);
        }
    }
}
