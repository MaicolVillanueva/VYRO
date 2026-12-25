package com.vyro.app;

import com.vyro.app.entity.OutboxReservaStock;
import com.vyro.app.repository.*;
import com.vyro.app.service.ReservaService;
import com.vyro.app.service.ReservaStockOutboxProcessor;
import com.vyro.app.service.ReservaStockOutboxTxService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Casos C y D contra PostgreSQL real (FOR UPDATE + REQUIRES_NEW), con heartbeat/lease
 * configurables para no esperar 5 minutos. Requiere SPRING_DATASOURCE_URL=jdbc:postgresql...
 * No usa rollback de clase: cada caso crea fixtures con sufijo unico y fecha_pedido antigua
 * para controlar el orden del bucle sobre una BD persistente.
 */
@SpringBootTest
@ActiveProfiles({"test", "ci"})
@Import({RenovadorInstrumentado.Config.class, ProcesadorOutboxInstrumentado.Config.class})
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = "jdbc:postgresql.*")
@TestPropertySource(properties = {
        "vyro.outbox.lease-minutos=1",
        "vyro.outbox.heartbeat-seconds=1"
})
class PostgresOutboxHeartbeatConcurrenciaTest {

    private static final Logger log = LoggerFactory.getLogger(PostgresOutboxHeartbeatConcurrenciaTest.class);

    /** Evidencia de pg_stat_activity / pg_locks de que B espera un lock concedido a A. */
    private record EsperaBloqueo(int pid, String waitEventType, String waitEvent,
                                 String blockingPids, long locksNoConcedidos) {}

    @Autowired private PlatformTransactionManager txManager;
    @Autowired private ReservaService reservaService;
    @Autowired private ReservaStockOutboxProcessor outboxProcessor;
    @Autowired private ProcesadorOutboxInstrumentado procInstrumentado;
    @Autowired private ReservaStockOutboxTxService outboxTxService;
    @Autowired private RenovadorInstrumentado renovador;
    @Autowired private OutboxReservaStockRepository outboxRepo;
    @Autowired private MovimientoProductoRepository movimientoRepo;
    @Autowired private ReservaStockProductoRepository reservaRepo;
    @Autowired private PedidoRepository pedidoRepo;
    @Autowired private InventarioProductoRepository inventarioRepo;
    @Autowired private ProductoVarianteRepository varianteRepo;
    @Autowired private ModeloRepository modeloRepo;
    @Autowired private TallaRepository tallaRepo;
    @Autowired private ColorRepository colorRepo;
    @Autowired private ClienteRepository clienteRepo;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private RolRepository rolRepo;
    @Autowired private EntityManager entityManager;

    private OutboxPruebaFixture fx;

    @BeforeEach
    void preparar() {
        renovador.antesDeNuevaTx = null;
        renovador.antesDeReservar = null;
        renovador.despuesDeTx = null;
        procInstrumentado.limpiar();
        fx = new OutboxPruebaFixture(txManager, reservaService, rolRepo, usuarioRepo, clienteRepo,
                modeloRepo, tallaRepo, colorRepo, varianteRepo, inventarioRepo, movimientoRepo,
                pedidoRepo, outboxRepo);
    }

    @AfterEach
    void limpiarHooks() {
        renovador.antesDeNuevaTx = null;
        renovador.antesDeReservar = null;
        renovador.despuesDeTx = null;
        procInstrumentado.limpiar();
    }

    @Test
    @DisplayName("PG C: FOR UPDATE durante pedido mas largo que heartbeat bloquea reclamo real de B (pg_stat_activity/pg_locks)")
    void pgPedidoLargoBloqueaReclamoConcurrenteConHeartbeatCorto() throws Exception {
        com.vyro.app.entity.Usuario u = fx.crearUsuario("PGHBC");
        OutboxPruebaFixture.VarianteStock vs = fx.crearVarianteYStock(u, "PGHBC", 5);
        OutboxPruebaFixture.PedidoCtx p = fx.crearPedido(u, vs.varianteId(), 5, fechaAntigua(10_000));
        Long outboxId = fx.crearOutbox(u, vs);

        CountDownLatch enLockA = new CountDownLatch(1);
        CountDownLatch liberarA = new CountDownLatch(1);
        CountDownLatch bVaAReclamar = new CountDownLatch(1);
        CountDownLatch dosCiclosHeartbeatProtegido = new CountDownLatch(2);
        AtomicInteger pidA = new AtomicInteger(-1);
        AtomicBoolean primero = new AtomicBoolean(true);
        AtomicBoolean leaseVencidoInyectado = new AtomicBoolean(false);
        AtomicBoolean protegida = new AtomicBoolean(false);
        AtomicLong instanteLiberacionA = new AtomicLong();
        AtomicLong instanteFinB = new AtomicLong();
        AtomicReference<Throwable> errorB = new AtomicReference<>();
        AtomicReference<String> tokenA = new AtomicReference<>();
        AtomicReference<LocalDateTime> lockedAtDentroDeTxA = new AtomicReference<>();
        AtomicReference<LocalDateTime> updatedAtDentroDeTxA = new AtomicReference<>();
        AtomicInteger heartbeatsProtegidosObservados = new AtomicInteger();
        AtomicInteger heartbeatsRenovadosMientrasProtegido = new AtomicInteger();
        AtomicInteger renovacionesExitosas = new AtomicInteger();

        // Carrera real de produccion: la version confirmada de la fila tiene lease vencido
        // cuando A inicia su tx REQUIRES_NEW. A toma FOR UPDATE y refrescara lockedAt al commit;
        // B, leyendo la version vencida, intenta actualizar ESA MISMA fila y espera el lock de A.
        renovador.antesDeNuevaTx = ev -> {
            if (outboxId.equals(ev.outboxId()) && leaseVencidoInyectado.compareAndSet(false, true)) {
                fx.forzarExpiracionLease(outboxId);
            }
        };

        renovador.antesDeReservar = ev -> {
            if (!outboxId.equals(ev.outboxId()) || !primero.compareAndSet(true, false)) return;
            tokenA.set(ev.claimToken());
            pidA.set(pidBackendActual());
            protegida.set(outboxTxService.estaFilaProtegida(outboxId));
            // Dentro de la tx REQUIRES_NEW de A (con FOR UPDATE ya tomado): el lease se refresco.
            OutboxReservaStock fila = outboxRepo.findById(outboxId).orElseThrow();
            lockedAtDentroDeTxA.set(fila.getLockedAt());
            updatedAtDentroDeTxA.set(fila.getUpdatedAt());
            enLockA.countDown();
            try {
                // Barrera: A mantiene abierta la tx REQUIRES_NEW con FOR UPDATE hasta que
                // la prueba confirme en PostgreSQL que B esta bloqueado esperando ese lock
                // y que el heartbeat evaluo >= 2 ciclos detectando la fila protegida.
                // 40s: margen para deteccion de bloqueo + >=2 ciclos heartbeat + aserciones bajo carga de CI.
                assertThat(liberarA.await(40, TimeUnit.SECONDS))
                        .as("A debe ser liberado por la prueba tras verificar bloqueo y heartbeat").isTrue();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        };

        // Observacion minima del heartbeat (sin alterar logica productiva): cuenta ciclos reales.
        procInstrumentado.onHeartbeat = ev -> {
            if (!outboxId.equals(ev.outboxId())) return;
            if (ev.filaProtegida()) {
                heartbeatsProtegidosObservados.incrementAndGet();
                dosCiclosHeartbeatProtegido.countDown();
            }
            if (ev.filaProtegida() && ev.leaseRenovado()) {
                heartbeatsRenovadosMientrasProtegido.incrementAndGet();
            }
            if (ev.leaseRenovado()) {
                renovacionesExitosas.incrementAndGet();
            }
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<ReservaStockOutboxProcessor.ResultadoOutbox> workerA = pool.submit(
                    () -> outboxProcessor.procesarOutbox(outboxId, "PG_TEST_C_A"));
            Future<Boolean> workerB = pool.submit(() -> {
                try {
                    assertThat(enLockA.await(15, TimeUnit.SECONDS)).isTrue();
                    bVaAReclamar.countDown();
                    // B usa otra conexion/tx: su UPDATE debe esperar el FOR UPDATE de A.
                    boolean reclamo = outboxTxService.reclamar(outboxId, "PG_TEST_C_B") != null;
                    instanteFinB.set(System.nanoTime());
                    return reclamo;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                } catch (Exception e) {
                    errorB.set(e);
                    instanteFinB.set(System.nanoTime());
                    return false;
                }
            });

            assertThat(enLockA.await(15, TimeUnit.SECONDS)).isTrue();
            assertThat(pidA.get()).as("se debe identificar el backend PostgreSQL de A").isPositive();
            assertThat(protegida).isTrue();
            assertThat(outboxTxService.estaFilaProtegida(outboxId)).isTrue();
            assertThat(tokenA.get()).as("A debe conservar token propietario dentro de su tx").isNotBlank();
            assertThat(lockedAtDentroDeTxA.get()).as("A refresco lockedAt dentro de su tx antes de liberar lock")
                    .isNotNull().isAfter(LocalDateTime.now().minusSeconds(30));
            assertThat(updatedAtDentroDeTxA.get()).as("A refresco updatedAt dentro de su tx").isNotNull();
            assertThat(bVaAReclamar.await(15, TimeUnit.SECONDS)).isTrue();

            // Verificacion real en PostgreSQL: B esperando lock, bloqueado por el backend de A.
            EsperaBloqueo espera = esperarBloqueoDeB(pidA.get(), 12_000);
            assertThat(espera.waitEventType())
                    .as("B debe estar esperando un lock de PostgreSQL (pidA=%s, B_done=%s, errorB=%s, pg=%s)",
                            pidA.get(), workerB.isDone(), errorB.get(), diagnosticoPg())
                    .isEqualTo("Lock");
            assertThat(espera.blockingPids()).as("pg_blocking_pids(B) debe contener el PID de A")
                    .contains(String.valueOf(pidA.get()));
            assertThat(espera.locksNoConcedidos()).as("B debe tener al menos un lock sin conceder").isPositive();
            log.info("Evidencia PostgreSQL de bloqueo real: pidA={}, pidB={}, wait_event_type={}, wait_event={}, " +
                            "pg_blocking_pids={}, locks_no_concedidos={}",
                    pidA.get(), espera.pid(), espera.waitEventType(), espera.waitEvent(),
                    espera.blockingPids(), espera.locksNoConcedidos());
            assertThat(workerA.isDone()).as("A sigue reteniendo el lock").isFalse();
            assertThat(workerB.isDone()).as("B no puede avanzar mientras A retiene FOR UPDATE").isFalse();

            // A debe permanecer procesando durante al menos 2 ciclos completos del heartbeat (1s).
            assertThat(dosCiclosHeartbeatProtegido.await(10, TimeUnit.SECONDS))
                    .as("el heartbeat debe evaluar >=2 ciclos mientras A mantiene la fila protegida").isTrue();
            assertThat(heartbeatsProtegidosObservados.get())
                    .as("deben observarse >=2 evaluaciones reales de heartbeat con fila protegida")
                    .isGreaterThanOrEqualTo(2);
            assertThat(heartbeatsRenovadosMientrasProtegido.get())
                    .as("heartbeat no debe ejecutar renovacion UPDATE mientras la fila esta protegida por A")
                    .isZero();

            // Tras los ciclos, B sigue bloqueado y A sigue siendo propietario.
            EsperaBloqueo esperaTrasCiclos = esperarBloqueoDeB(pidA.get(), 3_000);
            assertThat(esperaTrasCiclos.waitEventType()).as("B sigue esperando lock tras 2 ciclos de heartbeat").isEqualTo("Lock");
            assertThat(esperaTrasCiclos.blockingPids()).contains(String.valueOf(pidA.get()));
            assertThat(workerA.isDone()).as("A sigue vivo tras 2 ciclos de heartbeat").isFalse();
            assertThat(workerB.isDone()).as("B sigue bloqueado tras 2 ciclos de heartbeat").isFalse();
            assertThat(outboxTxService.estaFilaProtegida(outboxId)).as("A conserva la proteccion de fila").isTrue();

            instanteLiberacionA.set(System.nanoTime());
            liberarA.countDown();

            assertThat(workerA.get(45, TimeUnit.SECONDS))
                    .isEqualTo(ReservaStockOutboxProcessor.ResultadoOutbox.PROCESADO);
            assertThat(workerB.get(30, TimeUnit.SECONDS))
                    .as("B no debe reclamar: A commito con lease refrescado y marco PROCESADO").isFalse();
            assertThat(errorB.get()).as("B no debe fallar por error JDBC/de transaccion").isNull();
            assertThat(instanteFinB.get()).as("B solo termina despues de liberar la tx de A")
                    .isGreaterThanOrEqualTo(instanteLiberacionA.get());

            assertThat(fx.reservadoActivoDetalle(p.detalleId())).isEqualTo(5);
            OutboxReservaStock out = fx.outbox(outboxId);
            assertThat(out.getEstado()).isEqualTo("PROCESADO");
            assertThat(out.getClaimToken()).as("claimToken limpiado al procesar").isNull();
            assertThat(out.getLockedAt()).as("lockedAt limpiado al procesar").isNull();
            assertThat(out.getLockedBy()).as("lockedBy limpiado al procesar").isNull();
            assertThat(out.getIntentos()).as("solo A reclamo el evento; B nunca obtuvo propiedad").isEqualTo(1);
            assertThat(outboxTxService.marcarProcesado(outboxId, tokenA.get())).as("token de A ya no puede cerrar de nuevo").isFalse();
            assertThat(outboxTxService.estaFilaProtegida(outboxId)).isFalse();
            assertThat(transaccionesActivasEnPg()).isZero();

            // No quedan tareas heartbeat activas para el evento finalizado: no hay renovaciones exitosas
            // ni nuevas evaluaciones protegidas despues de cerrar/cancelar.
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(400));
            int protegidasAlFinalizar = heartbeatsProtegidosObservados.get();
            int renovacionesAlFinalizar = renovacionesExitosas.get();
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1500));
            assertThat(heartbeatsProtegidosObservados.get())
                    .as("sin evaluaciones protegidas nuevas tras finalizar/cancelar heartbeat")
                    .isEqualTo(protegidasAlFinalizar);
            assertThat(renovacionesExitosas.get())
                    .as("sin renovaciones exitosas tras finalizar/cancelar heartbeat")
                    .isEqualTo(renovacionesAlFinalizar);
        } finally {
            liberarA.countDown();
            pool.shutdownNow();
            assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    @DisplayName("PG D: REQUIRES_NEW conserva reservas confirmadas; perdida de propiedad detiene pedidos posteriores")
    void pgPerdidaPropiedadDetieneSiguientesPedidosSinTxGlobal() {
        LocalDateTime base = fechaAntigua(10);
        com.vyro.app.entity.Usuario u = fx.crearUsuario("PGHBD");
        OutboxPruebaFixture.VarianteStock v1 = fx.crearVarianteYStock(u, "PGHBD1", 3);
        OutboxPruebaFixture.VarianteStock v2 = fx.crearVarianteYStock(u, "PGHBD2", 3);
        OutboxPruebaFixture.VarianteStock v3 = fx.crearVarianteYStock(u, "PGHBD3", 3);
        // fechas antiguas y ordenadas: p1, p2, p3 son los primeros del lote en PostgreSQL persistente.
        OutboxPruebaFixture.PedidoCtx p1 = fx.crearPedido(u, v1.varianteId(), 2, base);
        OutboxPruebaFixture.PedidoCtx p2 = fx.crearPedido(u, v2.varianteId(), 2, base.plusMinutes(1));
        OutboxPruebaFixture.PedidoCtx p3 = fx.crearPedido(u, v3.varianteId(), 2, base.plusMinutes(2));
        Long outboxId = fx.crearOutbox(u, v1);

        List<Integer> pedidosConfirmados = new ArrayList<>();
        AtomicBoolean roboInyectado = new AtomicBoolean(false);
        AtomicBoolean huboTxGlobal = new AtomicBoolean(false);
        AtomicReference<String> tokenA = new AtomicReference<>();
        AtomicReference<String> tokenB = new AtomicReference<>();

        renovador.despuesDeTx = ev -> {
            if (!outboxId.equals(ev.outboxId())) return;
            pedidosConfirmados.add(ev.pedidoId());
            huboTxGlobal.set(huboTxGlobal.get() || TransactionSynchronizationManager.isActualTransactionActive());
            if (roboInyectado.compareAndSet(false, true)) {
                assertThat(ev.pedidoId()).as("p1 debe ser el primer pedido procesado").isEqualTo(p1.pedidoId());
                tokenA.set(ev.claimToken());
                // Tx de p1 ya commito: no hay lock de fila y B puede reclamar el lease vencido.
                fx.forzarExpiracionLease(outboxId);
                OutboxReservaStock nuevo = outboxTxService.reclamar(outboxId, "PG_TEST_D_B");
                assertThat(nuevo).isNotNull();
                tokenB.set(nuevo.getClaimToken());
            }
        };

        ReservaStockOutboxProcessor.ResultadoOutbox resultado =
                outboxProcessor.procesarOutbox(outboxId, "PG_TEST_D_A");

        assertThat(resultado).isEqualTo(ReservaStockOutboxProcessor.ResultadoOutbox.PROPIEDAD_PERDIDA);
        assertThat(huboTxGlobal).as("cada pedido corre en REQUIRES_NEW sin tx global").isFalse();
        assertThat(pedidosConfirmados).containsExactly(p1.pedidoId());
        // p1 commito en su tx propia: conserva exactamente las 2 unidades reservadas.
        assertThat(fx.reservadoActivoDetalle(p1.detalleId()))
                .as("reserva confirmada de p1 se conserva (sin tx global que la revierta)").isEqualTo(2);
        // p2 y p3 no llegaron a procesarse: sin cambios parciales.
        assertThat(fx.reservadoActivoDetalle(p2.detalleId())).isZero();
        assertThat(fx.reservadoActivoDetalle(p3.detalleId())).isZero();
        OutboxReservaStock out = fx.outbox(outboxId);
        assertThat(out.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(out.getClaimToken()).isEqualTo(tokenB.get());
        assertThat(out.getIntentos()).isEqualTo(2);
        assertThat(outboxTxService.marcarProcesado(outboxId, tokenA.get())).isFalse();
        assertThat(outboxTxService.marcarFallido(outboxId, tokenA.get(), "token antiguo")).isFalse();
        // El nuevo dueno puede cerrar el evento (deja la BD limpia para siguientes lotes).
        assertThat(outboxTxService.marcarProcesado(outboxId, tokenB.get())).isTrue();
        assertThat(fx.outbox(outboxId).getEstado()).isEqualTo("PROCESADO");
    }

    /**
     * Fecha anterior a cualquier fila persistente de ejecuciones previas (y estrictamente
     * decreciente entre ejecuciones), para que p1/p2/p3 sean siempre los primeros del lote.
     */
    private LocalDateTime fechaAntigua(int minutos) {
        return LocalDateTime.of(1900, 1, 1, 0, 0)
                .minusSeconds(System.currentTimeMillis() / 1000)
                .minusNanos(Math.floorMod(System.nanoTime(), 1_000_000_000L))
                .plusMinutes(minutos);
    }

    private int pidBackendActual() {
        return ((Number) entityManager.createNativeQuery("SELECT pg_backend_pid()").getSingleResult()).intValue();
    }

    /**
     * Sondea pg_stat_activity/pg_locks hasta confirmar que el backend de B esta esperando
     * un lock de PostgreSQL y que pg_blocking_pids(B) incluye al backend de A.
     */
    private EsperaBloqueo esperarBloqueoDeB(int pidA, long timeoutMs) throws InterruptedException {
        long fin = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        EsperaBloqueo ultima = null;
        while (System.nanoTime() < fin) {
            Optional<EsperaBloqueo> espera = esperaBloqueoDeReclamo();
            if (espera.isPresent()) {
                ultima = espera.get();
                if (ultima.blockingPids().contains(String.valueOf(pidA)) && ultima.locksNoConcedidos() > 0) {
                    return ultima;
                }
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
        }
        return ultima != null ? ultima : new EsperaBloqueo(-1, "SIN_EVIDENCIA", "SIN_EVIDENCIA", "", 0L);
    }

    private Optional<EsperaBloqueo> esperaBloqueoDeReclamo() {
        try {
            Object[] fila = (Object[]) entityManager.createNativeQuery(
                    "SELECT a.pid, a.wait_event_type, a.wait_event, pg_blocking_pids(a.pid)::text, " +
                            " (SELECT count(*) FROM pg_locks l WHERE l.pid = a.pid AND NOT l.granted) " +
                            "FROM pg_stat_activity a " +
                            "WHERE a.datname = current_database() AND a.pid <> pg_backend_pid() " +
                            "  AND a.state = 'active' AND a.query ILIKE '%outbox_reserva_stock%' " +
                            "  AND a.wait_event_type = 'Lock' " +
                            "ORDER BY a.pid LIMIT 1").getSingleResult();
            return Optional.of(new EsperaBloqueo(((Number) fila[0]).intValue(),
                    (String) fila[1], (String) fila[2], (String) fila[3], ((Number) fila[4]).longValue()));
        } catch (NoResultException e) {
            return Optional.empty();
        }
    }

    private String diagnosticoPg() {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(
                "SELECT a.pid, a.state, a.wait_event_type, a.wait_event, pg_blocking_pids(a.pid)::text, " +
                        "left(replace(a.query, chr(10), ' '), 90) FROM pg_stat_activity a " +
                        "WHERE a.datname = current_database() ORDER BY a.pid").getResultList();
        return rows.stream().map(r -> java.util.Arrays.toString(r)).collect(java.util.stream.Collectors.joining(" | "));
    }

    private int transaccionesActivasEnPg() {
        var q = entityManager.createNativeQuery(
                "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() " +
                        "AND state = 'active' AND pid <> pg_backend_pid()");
        return ((Number) q.getSingleResult()).intValue();
    }
}

