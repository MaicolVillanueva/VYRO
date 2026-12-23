package com.vyro.app.service;

import com.vyro.app.entity.OutboxReservaStock;
import com.vyro.app.entity.Pedido;
import com.vyro.app.repository.OutboxReservaStockRepository;
import com.vyro.app.repository.PedidoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReservaStockOutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(ReservaStockOutboxProcessor.class);
    private static final int MAX_EVENTOS_POR_EJECUCION = 20;

    private final OutboxReservaStockRepository outboxRepo;
    private final ReservaStockOutboxTxService txService;
    private final ReservaPedidoRenovador pedidoRenovador;
    private final PedidoRepository pedidoRepo;

    public ReservaStockOutboxProcessor(OutboxReservaStockRepository outboxRepo,
                                       ReservaStockOutboxTxService txService,
                                       ReservaPedidoRenovador pedidoRenovador,
                                       PedidoRepository pedidoRepo) {
        this.outboxRepo = outboxRepo;
        this.txService = txService;
        this.pedidoRenovador = pedidoRenovador;
        this.pedidoRepo = pedidoRepo;
    }

    /** Procesa un evento outbox por id (llamado por listener AFTER_COMMIT o recuperacion). */
    public void procesarOutbox(Long outboxId, String origen) {
        if (outboxId == null) return;
        OutboxReservaStock claimed = txService.reclamar(outboxId, origen);
        if (claimed == null) {
            log.debug("Outbox {} no reclamado (ya procesado/en curso/no elegible/no existe). origen={}", outboxId, origen);
            return;
        }
        procesarEventoReclamado(claimed, origen);
    }

    /** Renovacion manual (boton). Procesa cada pedido en tx independiente. */
    public int renovarTodosPendientesManual() {
        List<Integer> pedidoIds = pedidoRepo.findByEstadoNotInOrderByFechaPedidoAsc(
                        List.of("ENTREGADO", "CANCELADO"))
                .stream()
                .map(Pedido::getIdPedido)
                .filter(id -> id != null)
                .toList();
        int totalReservado = 0;
        List<String> fallos = new ArrayList<>();
        for (Integer pedidoId : pedidoIds) {
            try {
                totalReservado += pedidoRenovador.renovarPedidoNuevaTxResultado(pedidoId, null);
            } catch (Exception e) {
                String msg = "pedidoId=" + pedidoId + ": " + e.getClass().getSimpleName() + " - " + safeMsg(e);
                fallos.add(msg);
                log.error("Renovacion manual: fallo pedido {} (aislado, se continua)", pedidoId, e);
            }
        }
        if (!fallos.isEmpty()) {
            log.error("Renovacion manual termino con fallos: {}", String.join(" | ", fallos));
        }
        return totalReservado;
    }

    /** Recupera eventos pendientes/fallidos/stale elegibles. Limita lote por ejecucion. */
    public int procesarPendientes(String origen) {
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime umbral = ahora.minusMinutes(ReservaStockOutboxTxService.LEASE_MINUTOS);
        List<OutboxReservaStock> pendientes = outboxRepo.findPendientes(
                ahora, umbral, ReservaStockOutboxTxService.MAX_INTENTOS,
                PageRequest.of(0, MAX_EVENTOS_POR_EJECUCION));
        int procesados = 0;
        for (OutboxReservaStock outbox : pendientes) {
            try {
                procesarOutbox(outbox.getIdOutbox(), origen);
                procesados++;
            } catch (Exception e) {
                // Error inesperado fuera del procesamiento por pedido: se registra y se continua.
                log.error("Error inesperado procesando outbox {} (origen={})", outbox.getIdOutbox(), origen, e);
            }
        }
        return procesados;
    }

    private void procesarEventoReclamado(OutboxReservaStock claimed, String origen) {
        Long outboxId = claimed.getIdOutbox();
        String token = claimed.getClaimToken();
        log.info("Procesando outbox {} (movimiento={}, variante={}, tipo={}, intento={}, token={}, origen={})",
                outboxId, claimed.getIdMovimientoProducto(), claimed.getIdVariante(),
                claimed.getTipoMovimiento(), claimed.getIntentos(), token, origen);

        List<Integer> pedidoIds = pedidoRepo.findByEstadoNotInOrderByFechaPedidoAsc(
                        List.of("ENTREGADO", "CANCELADO"))
                .stream()
                .map(Pedido::getIdPedido)
                .filter(id -> id != null)
                .toList();

        List<String> fallos = new ArrayList<>();
        int ok = 0;
        for (Integer pedidoId : pedidoIds) {
            try {
                pedidoRenovador.renovarPedidoNuevaTx(pedidoId, outboxId);
                ok++;
            } catch (Exception e) {
                String msg = "pedidoId=" + pedidoId + ": " + e.getClass().getSimpleName() + " - " + safeMsg(e);
                fallos.add(msg);
                log.error("Outbox {} fallo renovando pedido {} (movimiento={}, variante={}, token={})",
                        outboxId, pedidoId, claimed.getIdMovimientoProducto(), claimed.getIdVariante(), token, e);
            }
        }

        if (fallos.isEmpty()) {
            boolean marcado = txService.marcarProcesado(outboxId, token);
            if (marcado) {
                log.info("Outbox {} procesado OK (movimiento={}, variante={}, pedidosProcesados={}, token={})",
                        outboxId, claimed.getIdMovimientoProducto(), claimed.getIdVariante(), ok, token);
            }
        } else {
            String resumen = "Fallaron " + fallos.size() + " de " + pedidoIds.size() + " pedidos. "
                    + String.join(" | ", fallos);
            txService.marcarFallido(outboxId, token, resumen);
        }
    }

    private String safeMsg(Exception e) {
        String m = e.getMessage();
        if (m == null) return "(sin mensaje)";
        return m.length() > 200 ? m.substring(0, 200) : m;
    }
}
