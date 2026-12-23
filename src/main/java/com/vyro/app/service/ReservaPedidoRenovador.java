package com.vyro.app.service;

import com.vyro.app.entity.Pedido;
import com.vyro.app.repository.PedidoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservaPedidoRenovador {

    private static final Logger log = LoggerFactory.getLogger(ReservaPedidoRenovador.class);

    private final PedidoRepository pedidoRepo;
    private final ReservaService reservaService;

    public ReservaPedidoRenovador(PedidoRepository pedidoRepo, ReservaService reservaService) {
        this.pedidoRepo = pedidoRepo;
        this.reservaService = reservaService;
    }

    /**
     * Procesa un solo pedido en una transaccion independiente.
     * Recarga estado actual y delega en reservarPedido() que aplica
     * PEDIDO -> INVENTARIO (variantes asc) y omite pedidos terminales.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void renovarPedidoNuevaTx(Integer pedidoId, Long outboxId) {
        renovarPedidoNuevaTxResultado(pedidoId, outboxId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int renovarPedidoNuevaTxResultado(Integer pedidoId, Long outboxId) {
        if (pedidoId == null) return 0;
        Pedido pedido = pedidoRepo.findById(pedidoId).orElse(null);
        if (pedido == null) {
            log.warn("Outbox {}: pedido {} no existe, se omite", outboxId, pedidoId);
            return 0;
        }
        String estado = pedido.getEstado() == null ? "" : pedido.getEstado().trim().toUpperCase();
        if ("ENTREGADO".equals(estado) || "CANCELADO".equals(estado)) {
            log.debug("Outbox {}: pedido {} en estado {} no se renueva", outboxId, pedidoId, estado);
            return 0;
        }
        int reservadas = reservaService.reservarPedido(pedido);
        log.info("Outbox {}: pedido {} procesado (estado={}), pares reservados en esta pasada={}",
                outboxId, pedidoId, estado, reservadas);
        return reservadas;
    }
}
