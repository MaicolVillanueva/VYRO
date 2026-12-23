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

    public enum ResultadoOutbox {
        PROCESADO,
        FALLIDO,
        NO_RECLAMADO,
        PROPIEDAD_PERDIDA,
        ERROR
    }

    public static class ResumenLote {
        public final int encontrados;
        public final int reclamados;
        public final int procesadosOk;
        public final int fallidos;
        public final int noReclamados;
        public final int agotadosMarcados;
        public ResumenLote(int encontrados, int reclamados, int procesadosOk, int fallidos, int noReclamados, int agotadosMarcados) {
            this.encontrados = encontrados;
            this.reclamados = reclamados;
            this.procesadosOk = procesadosOk;
            this.fallidos = fallidos;
            this.noReclamados = noReclamados;
            this.agotadosMarcados = agotadosMarcados;
        }
    }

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
    public ResultadoOutbox procesarOutbox(Long outboxId, String origen) {
        if (outboxId == null) return ResultadoOutbox.NO_RECLAMADO;
        try {
            OutboxReservaStock claimed = txService.reclamar(outboxId, origen);
            if (claimed == null) {
                log.debug("Outbox {} no reclamado (ya procesado/en curso/no elegible/no existe). origen={}", outboxId, origen);
                return ResultadoOutbox.NO_RECLAMADO;
            }
            return procesarEventoReclamado(claimed, origen);
        } catch (Exception e) {
            log.error("Error inesperado procesando outbox {} (origen={})", outboxId, origen, e);
            return ResultadoOutbox.ERROR;
        }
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
        return procesarPendientesDetallado(origen).procesadosOk;
    }

    public ResumenLote procesarPendientesDetallado(String origen) {
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime umbral = ahora.minusMinutes(ReservaStockOutboxTxService.LEASE_MINUTOS);

        // Marcar EN_PROCESO agotados con lease vencido como FALLIDO terminal (sin auto-reintento).
        int agotadosMarcados = 0;
        List<OutboxReservaStock> agotadosStale = outboxRepo.findAgotadosStale(
                umbral, ReservaStockOutboxTxService.MAX_INTENTOS,
                PageRequest.of(0, MAX_EVENTOS_POR_EJECUCION));
        for (OutboxReservaStock outbox : agotadosStale) {
            try {
                if (txService.marcarAgotadoStale(outbox.getIdOutbox())) {
                    agotadosMarcados++;
                }
            } catch (Exception e) {
                log.error("Error marcando outbox agotado/stale {} (origen={})", outbox.getIdOutbox(), origen, e);
            }
        }

        ahora = LocalDateTime.now();
        umbral = ahora.minusMinutes(ReservaStockOutboxTxService.LEASE_MINUTOS);
        List<OutboxReservaStock> pendientes = outboxRepo.findPendientes(
                ahora, umbral, ReservaStockOutboxTxService.MAX_INTENTOS,
                PageRequest.of(0, MAX_EVENTOS_POR_EJECUCION));
        int encontrados = pendientes.size();
        int reclamados = 0;
        int procesadosOk = 0;
        int fallidos = 0;
        int noReclamados = 0;

        for (OutboxReservaStock outbox : pendientes) {
            ResultadoOutbox r;
            try {
                r = procesarOutbox(outbox.getIdOutbox(), origen);
            } catch (Exception e) {
                log.error("Error inesperado procesando outbox {} (origen={})", outbox.getIdOutbox(), origen, e);
                r = ResultadoOutbox.ERROR;
            }
            switch (r) {
                case PROCESADO -> { reclamados++; procesadosOk++; }
                case FALLIDO, PROPIEDAD_PERDIDA, ERROR -> { reclamados++; fallidos++; }
                case NO_RECLAMADO -> noReclamados++;
            }
        }
        log.info("Outbox lote origen={}: encontrados={}, reclamados={}, procesadosOk={}, fallidos={}, noReclamados={}, agotadosMarcados={}",
                origen, encontrados, reclamados, procesadosOk, fallidos, noReclamados, agotadosMarcados);
        return new ResumenLote(encontrados, reclamados, procesadosOk, fallidos, noReclamados, agotadosMarcados);
    }

    private ResultadoOutbox procesarEventoReclamado(OutboxReservaStock claimed, String origen) {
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
        for (int i = 0; i < pedidoIds.size(); i++) {
            Integer pedidoId = pedidoIds.get(i);
            // Renovacion de lease/propiedad entre pedidos: evita que otro worker reclame
            // mientras este sigue procesando normalmente un lote largo.
            if (i > 0 && !txService.renovarLease(outboxId, token)) {
                log.warn("Se pierde propiedad del outbox {} antes de pedido {} (token={}); se aborta procesamiento seguro", outboxId, pedidoId, token);
                return ResultadoOutbox.PROPIEDAD_PERDIDA;
            }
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

        // Verificar propiedad antes de finalizar.
        if (fallos.isEmpty()) {
            boolean marcado = txService.marcarProcesado(outboxId, token);
            if (marcado) {
                log.info("Outbox {} procesado OK (movimiento={}, variante={}, pedidosProcesados={}, token={})",
                        outboxId, claimed.getIdMovimientoProducto(), claimed.getIdVariante(), ok, token);
                return ResultadoOutbox.PROCESADO;
            }
            log.warn("Outbox {} termino procesamiento pero se perdio propiedad al marcar PROCESADO (token={})", outboxId, token);
            return ResultadoOutbox.PROPIEDAD_PERDIDA;
        } else {
            String resumen = "Fallaron " + fallos.size() + " de " + pedidoIds.size() + " pedidos. "
                    + String.join(" | ", fallos);
            boolean marcado = txService.marcarFallido(outboxId, token, resumen);
            if (!marcado) {
                log.warn("Outbox {} fallo pero se perdio propiedad al marcar FALLIDO (token={})", outboxId, token);
                return ResultadoOutbox.PROPIEDAD_PERDIDA;
            }
            return ResultadoOutbox.FALLIDO;
        }
    }

    private String safeMsg(Exception e) {
        String m = e.getMessage();
        if (m == null) return "(sin mensaje)";
        return m.length() > 200 ? m.substring(0, 200) : m;
    }
}
