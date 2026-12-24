package com.vyro.app.service;

import com.vyro.app.entity.Pedido;
import com.vyro.app.repository.PedidoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ReservaPedidoRenovador {

    private static final Logger log = LoggerFactory.getLogger(ReservaPedidoRenovador.class);

    private final PedidoRepository pedidoRepo;
    private final ReservaService reservaService;
    private final ReservaStockOutboxTxService outboxTxService;
    private final TransactionTemplate requiresNewTx;

    @org.springframework.beans.factory.annotation.Autowired
    public ReservaPedidoRenovador(PedidoRepository pedidoRepo, ReservaService reservaService,
                                  ReservaStockOutboxTxService outboxTxService,
                                  PlatformTransactionManager txManager) {
        this.pedidoRepo = pedidoRepo;
        this.reservaService = reservaService;
        this.outboxTxService = outboxTxService;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Constructor de compatibilidad para tests/manual wiring sin outbox. */
    public ReservaPedidoRenovador(PedidoRepository pedidoRepo, ReservaService reservaService,
                                  PlatformTransactionManager txManager) {
        this(pedidoRepo, reservaService, null, txManager);
    }

    public void renovarPedidoNuevaTx(Integer pedidoId, Long outboxId) {
        renovarPedidoNuevaTxResultado(pedidoId, outboxId, null);
    }

    public int renovarPedidoNuevaTxResultado(Integer pedidoId, Long outboxId) {
        return renovarPedidoNuevaTxResultado(pedidoId, outboxId, null);
    }

    /**
     * Procesa un pedido en tx independiente (REQUIRES_NEW programatica, sin depender de proxy).
     * Si se provee claimToken, verifica propiedad del outbox DENTRO de esa transaccion antes
     * de reservar (fencing): si la propiedad se perdio, lanza excepcion y la tx hace rollback.
     */
    public int renovarPedidoNuevaTxResultado(Integer pedidoId, Long outboxId, String claimToken) {
        if (requiresNewTx == null) {
            // compatibilidad: ejecucion directa (caller debe manejar tx)
            return renovarPedidoNuevaTxResultadoInterno(pedidoId, outboxId, claimToken);
        }
        Integer r = requiresNewTx.execute(status -> renovarPedidoNuevaTxResultadoInterno(pedidoId, outboxId, claimToken));
        return r == null ? 0 : r;
    }

    private int renovarPedidoNuevaTxResultadoInterno(Integer pedidoId, Long outboxId, String claimToken) {
        if (outboxId != null && claimToken != null && outboxTxService != null) {
            // Lock transaccional real de la fila outbox + validacion token dentro de la tx REQUIRES_NEW.
            // Impide que otro worker reclame mientras se modifican reservas; si se perdio propiedad, rollback.
            outboxTxService.asegurarPropiedadParaReserva(outboxId, claimToken);
        }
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
        // Punto de extension protegido (no-op en produccion) para instrumentacion/pruebas
        // dentro de la tx REQUIRES_NEW, con el lock de fila del outbox ya adquirido.
        antesDeReservarPedidoEnTx(pedidoId, outboxId, claimToken);
        int reservadas = reservaService.reservarPedido(pedido);
        log.info("Outbox {}: pedido {} procesado (estado={}), pares reservados en esta pasada={}",
                outboxId, pedidoId, estado, reservadas);
        return reservadas;
    }

    protected void antesDeReservarPedidoEnTx(Integer pedidoId, Long outboxId, String claimToken) {
        // No-op por defecto.
    }
}
