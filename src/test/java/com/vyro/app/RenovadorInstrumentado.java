package com.vyro.app;

import com.vyro.app.repository.PedidoRepository;
import com.vyro.app.service.ReservaPedidoRenovador;
import com.vyro.app.service.ReservaService;
import com.vyro.app.service.ReservaStockOutboxTxService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.function.Consumer;

/**
 * Renovador de pruebas: expone hooks deterministas dentro de la tx REQUIRES_NEW
 * (con FOR UPDATE ya tomado) y justo despues de confirmar cada pedido.
 * En produccion se usa ReservaPedidoRenovador sin instrumentacion.
 */
public class RenovadorInstrumentado extends ReservaPedidoRenovador {

    public record Evento(Integer pedidoId, Long outboxId, String claimToken) {}

    public volatile Consumer<Evento> antesDeNuevaTx;
    public volatile Consumer<Evento> antesDeReservar;
    public volatile Consumer<Evento> despuesDeTx;

    public RenovadorInstrumentado(PedidoRepository pedidoRepo, ReservaService reservaService,
                                  ReservaStockOutboxTxService outboxTxService,
                                  PlatformTransactionManager txManager) {
        super(pedidoRepo, reservaService, outboxTxService, txManager);
    }

    @Override
    protected void antesDeReservarPedidoEnTx(Integer pedidoId, Long outboxId, String claimToken) {
        Consumer<Evento> hook = antesDeReservar;
        if (hook != null) {
            hook.accept(new Evento(pedidoId, outboxId, claimToken));
        }
    }

    @Override
    public int renovarPedidoNuevaTxResultado(Integer pedidoId, Long outboxId, String claimToken) {
        Consumer<Evento> pre = antesDeNuevaTx;
        if (pre != null) {
            pre.accept(new Evento(pedidoId, outboxId, claimToken));
        }
        int reservadas = super.renovarPedidoNuevaTxResultado(pedidoId, outboxId, claimToken);
        Consumer<Evento> hook = despuesDeTx;
        if (hook != null) {
            hook.accept(new Evento(pedidoId, outboxId, claimToken));
        }
        return reservadas;
    }

    @TestConfiguration
    public static class Config {
        @Bean
        @Primary
        public RenovadorInstrumentado renovadorInstrumentado(PedidoRepository pedidoRepo,
                                                             ReservaService reservaService,
                                                             ReservaStockOutboxTxService outboxTxService,
                                                             PlatformTransactionManager txManager) {
            return new RenovadorInstrumentado(pedidoRepo, reservaService, outboxTxService, txManager);
        }
    }
}
