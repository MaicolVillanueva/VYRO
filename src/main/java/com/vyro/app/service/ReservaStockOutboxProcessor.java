package com.vyro.app.service;

import com.vyro.app.entity.OutboxReservaStock;
import com.vyro.app.entity.Pedido;
import com.vyro.app.repository.OutboxReservaStockRepository;
import com.vyro.app.repository.PedidoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class ReservaStockOutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(ReservaStockOutboxProcessor.class);
    private static final int MAX_EVENTOS_POR_EJECUCION = 20;
    static final long LEASE_HEARTBEAT_SECONDS = 90L;

    public enum ResultadoOutbox {
        PROCESADO,
        FALLIDO,
        NO_RECLAMADO,
        PROPIEDAD_PERDIDA,
        ERROR_RECLAMACION,
        ERROR_PROCESAMIENTO
    }

    public static class ResumenLote {
        public final int encontrados;
        public final int reclamados;
        public final int procesadosOk;
        public final int fallidos;
        public final int noReclamados;
        public final int propiedadPerdida;
        public final int erroresReclamacion;
        public final int erroresProcesamiento;
        public final int agotadosMarcados;
        public ResumenLote(int encontrados, int reclamados, int procesadosOk, int fallidos, int noReclamados,
                           int propiedadPerdida, int erroresReclamacion, int erroresProcesamiento, int agotadosMarcados) {
            this.encontrados = encontrados;
            this.reclamados = reclamados;
            this.procesadosOk = procesadosOk;
            this.fallidos = fallidos;
            this.noReclamados = noReclamados;
            this.propiedadPerdida = propiedadPerdida;
            this.erroresReclamacion = erroresReclamacion;
            this.erroresProcesamiento = erroresProcesamiento;
            this.agotadosMarcados = agotadosMarcados;
        }
    }

    private final OutboxReservaStockRepository outboxRepo;
    private final ReservaStockOutboxTxService txService;
    private final ReservaPedidoRenovador pedidoRenovador;
    private final PedidoRepository pedidoRepo;

    @Value("${vyro.outbox.heartbeat-seconds:90}")
    private long heartbeatSeconds = LEASE_HEARTBEAT_SECONDS;

    // Pool compartido/controlado (evita crear hilos ilimitados por evento).
    private final ScheduledExecutorService leaseHeartbeatPool = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "outbox-lease-heartbeat");
        t.setDaemon(true);
        return t;
    });

    public ReservaStockOutboxProcessor(OutboxReservaStockRepository outboxRepo,
                                       ReservaStockOutboxTxService txService,
                                       ReservaPedidoRenovador pedidoRenovador,
                                       PedidoRepository pedidoRepo) {
        this.outboxRepo = outboxRepo;
        this.txService = txService;
        this.pedidoRenovador = pedidoRenovador;
        this.pedidoRepo = pedidoRepo;
    }

    @PreDestroy
    void shutdownHeartbeatPool() {
        leaseHeartbeatPool.shutdownNow();
    }

    /** Procesa un evento outbox por id (llamado por listener AFTER_COMMIT o recuperacion). */
    public ResultadoOutbox procesarOutbox(Long outboxId, String origen) {
        if (outboxId == null) return ResultadoOutbox.NO_RECLAMADO;
        final OutboxReservaStock claimed;
        try {
            claimed = txService.reclamar(outboxId, origen);
        } catch (Exception e) {
            log.error("Error reclamando outbox {} (origen={})", outboxId, origen, e);
            return ResultadoOutbox.ERROR_RECLAMACION;
        }
        if (claimed == null) {
            log.debug("Outbox {} no reclamado (ya procesado/en curso/no elegible/no existe). origen={}", outboxId, origen);
            return ResultadoOutbox.NO_RECLAMADO;
        }
        return procesarEventoReclamado(claimed, origen);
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
        LocalDateTime umbral = ahora.minusMinutes(txService.getLeaseMinutos());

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
        umbral = ahora.minusMinutes(txService.getLeaseMinutos());
        List<OutboxReservaStock> pendientes = outboxRepo.findPendientes(
                ahora, umbral, ReservaStockOutboxTxService.MAX_INTENTOS,
                PageRequest.of(0, MAX_EVENTOS_POR_EJECUCION));
        int encontrados = pendientes.size();
        int reclamados = 0;
        int procesadosOk = 0;
        int fallidos = 0;
        int noReclamados = 0;
        int propiedadPerdida = 0;
        int erroresReclamacion = 0;
        int erroresProcesamiento = 0;

        for (OutboxReservaStock outbox : pendientes) {
            ResultadoOutbox r;
            try {
                r = procesarOutbox(outbox.getIdOutbox(), origen);
            } catch (Exception e) {
                // procesarOutbox ya captura errores; esto es defensa extra.
                log.error("Error inesperado procesando outbox {} (origen={})", outbox.getIdOutbox(), origen, e);
                r = ResultadoOutbox.ERROR_PROCESAMIENTO;
            }
            switch (r) {
                case PROCESADO -> { reclamados++; procesadosOk++; }
                case FALLIDO -> { reclamados++; fallidos++; }
                case PROPIEDAD_PERDIDA -> { reclamados++; propiedadPerdida++; }
                case ERROR_PROCESAMIENTO -> { reclamados++; erroresProcesamiento++; }
                case ERROR_RECLAMACION -> erroresReclamacion++;
                case NO_RECLAMADO -> noReclamados++;
            }
        }
        // Invariantes: encontrados = reclamados + noReclamados + erroresReclamacion
        //              reclamados = procesadosOk + fallidos + propiedadPerdida + erroresProcesamiento
        log.info("Outbox lote origen={}: encontrados={}, reclamados={}, procesadosOk={}, fallidos={}, noReclamados={}, propiedadPerdida={}, erroresReclamacion={}, erroresProcesamiento={}, agotadosMarcados={}",
                origen, encontrados, reclamados, procesadosOk, fallidos, noReclamados, propiedadPerdida, erroresReclamacion, erroresProcesamiento, agotadosMarcados);
        return new ResumenLote(encontrados, reclamados, procesadosOk, fallidos, noReclamados, propiedadPerdida, erroresReclamacion, erroresProcesamiento, agotadosMarcados);
    }

    private ResultadoOutbox procesarEventoReclamado(OutboxReservaStock claimed, String origen) {
        Long outboxId = claimed.getIdOutbox();
        String token = claimed.getClaimToken();
        log.info("Procesando outbox {} (movimiento={}, variante={}, tipo={}, intento={}, token={}, origen={})",
                outboxId, claimed.getIdMovimientoProducto(), claimed.getIdVariante(),
                claimed.getTipoMovimiento(), claimed.getIntentos(), token, origen);

        AtomicBoolean ownershipLost = new AtomicBoolean(false);
        AtomicBoolean finished = new AtomicBoolean(false);
        final ScheduledFuture<?> heartbeatFuture;
        try {
            // Heartbeat compartido: renueva lease periodicamente mientras el worker vive.
            // No renueva inmediatamente ni si el procesamiento termina antes del delay.
            // Si la tx del pedido tiene lock de fila, se omite el UPDATE (sin esperas ni robo de propiedad).
            heartbeatFuture = leaseHeartbeatPool.scheduleWithFixedDelay(() -> {
                if (finished.get() || ownershipLost.get()) {
                    return;
                }
                // Si una tx de pedido sostiene FOR UPDATE sobre la fila, no competir:
                // esa tx refrescara el lease antes de liberar el bloqueo.
                boolean filaProtegida = txService.estaFilaProtegida(outboxId);
                if (finished.get() || ownershipLost.get()) {
                    return;
                }
                if (filaProtegida) {
                    observarHeartbeat(outboxId, token, true, false);
                    return;
                }
                try {
                    boolean okLease = txService.renovarLease(outboxId, token);
                    if (finished.get() || ownershipLost.get()) {
                        return;
                    }
                    observarHeartbeat(outboxId, token, false, okLease);
                    if (!okLease) {
                        ownershipLost.set(true);
                        log.warn("Lease outbox {} no renovado (propiedad perdida/procesado). Se detendra procesamiento. token={}", outboxId, token);
                    }
                } catch (Exception e) {
                    // No matar el heartbeat por error transitorio; siguiente intento reintentara.
                    if (!finished.get() && !ownershipLost.get()) {
                        observarHeartbeat(outboxId, token, false, false);
                    }
                    log.warn("Error renovando lease outbox {} (token={}): {}", outboxId, token, safeMsg(e));
                }
            }, heartbeatSeconds, heartbeatSeconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            // No se pudo programar heartbeat: continuar con proteccion transaccional por lock/token.
            log.warn("No se pudo programar heartbeat de outbox {} (token={}); se continua con fencing transaccional: {}",
                    outboxId, token, safeMsg(e));
            return procesarEventoReclamadoConGuard(claimed, origen, ownershipLost, finished, null);
        }

        return procesarEventoReclamadoConGuard(claimed, origen, ownershipLost, finished, heartbeatFuture);
    }

    private ResultadoOutbox procesarEventoReclamadoConGuard(OutboxReservaStock claimed, String origen,
                                                             AtomicBoolean ownershipLost, AtomicBoolean finished,
                                                             ScheduledFuture<?> heartbeatFuture) {
        Long outboxId = claimed.getIdOutbox();
        String token = claimed.getClaimToken();
        try {
            List<Integer> pedidoIds = pedidoRepo.findByEstadoNotInOrderByFechaPedidoAsc(
                            List.of("ENTREGADO", "CANCELADO"))
                    .stream()
                    .map(Pedido::getIdPedido)
                    .filter(id -> id != null)
                    .toList();

            List<String> fallos = new ArrayList<>();
            int ok = 0;
            for (Integer pedidoId : pedidoIds) {
                if (finished.get() || ownershipLost.get() || !txService.esPropietario(outboxId, token)) {
                    ownershipLost.set(true);
                    log.warn("Se pierde propiedad del outbox {} antes de pedido {} (token={}); se aborta procesamiento seguro", outboxId, pedidoId, token);
                    return ResultadoOutbox.PROPIEDAD_PERDIDA;
                }

                try {
                    // La verificacion de propiedad + lock de fila ocurre dentro de la tx REQUIRES_NEW del pedido.
                    pedidoRenovador.renovarPedidoNuevaTxResultado(pedidoId, outboxId, token);
                    ok++;
                } catch (Exception e) {
                    // Si fallo por perdida de propiedad, no registrar como fallo de negocio del evento.
                    if (ownershipLost.get() || isOwnershipLoss(e) || !txService.esPropietario(outboxId, token)) {
                        ownershipLost.set(true);
                        log.warn("Outbox {} perdio propiedad durante pedido {} (token={}); se aborta sin marcar con token ajeno", outboxId, pedidoId, token);
                        return ResultadoOutbox.PROPIEDAD_PERDIDA;
                    }
                    String msg = "pedidoId=" + pedidoId + ": " + e.getClass().getSimpleName() + " - " + safeMsg(e);
                    fallos.add(msg);
                    log.error("Outbox {} fallo renovando pedido {} (movimiento={}, variante={}, token={})",
                            outboxId, pedidoId, claimed.getIdMovimientoProducto(), claimed.getIdVariante(), token, e);
                }
            }

            if (ownershipLost.get() || !txService.esPropietario(outboxId, token)) {
                log.warn("Se pierde propiedad del outbox {} antes de finalizar (token={})", outboxId, token);
                return ResultadoOutbox.PROPIEDAD_PERDIDA;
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
        } catch (Exception e) {
            // Error inesperado DESPUES de reclamar: intentar registrar fallo con el mismo token.
            log.error("Error inesperado post-reclamo en outbox {} (movimiento={}, variante={}, token={}, origen={})",
                    outboxId, claimed.getIdMovimientoProducto(), claimed.getIdVariante(), token, origen, e);
            try {
                boolean marcado = txService.marcarFallido(outboxId, token,
                        "ERROR_PROCESAMIENTO: " + e.getClass().getSimpleName() + " - " + safeMsg(e));
                if (!marcado) {
                    log.warn("No se pudo registrar ERROR_PROCESAMIENTO de outbox {} (propiedad perdida o estado no elegible, token={})", outboxId, token);
                    return ResultadoOutbox.PROPIEDAD_PERDIDA;
                }
            } catch (Exception markEx) {
                log.error("No se pudo marcar fallo post-reclamo de outbox {} (token={})", outboxId, token, markEx);
            }
            return ResultadoOutbox.ERROR_PROCESAMIENTO;
        } finally {
            finished.set(true);
            if (heartbeatFuture != null) {
                heartbeatFuture.cancel(false); // no interrumpir si ya esta ejecutando; tx/DB decidiran
            }
        }
    }

    /**
     * Hook de observabilidad (tests): se invoca en cada evaluacion del heartbeat.
     * No altera el flujo productivo.
     */
    protected void observarHeartbeat(Long outboxId, String claimToken, boolean filaProtegida, boolean leaseRenovado) {
        // no-op
    }

    private boolean isOwnershipLoss(Exception e) {
        String msg = e.getMessage();
        return msg != null && msg.contains("Propiedad de outbox perdida");
    }

    private String safeMsg(Exception e) {
        String m = e.getMessage();
        if (m == null) return "(sin mensaje)";
        return m.length() > 200 ? m.substring(0, 200) : m;
    }
}
