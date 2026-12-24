package com.vyro.app;

import com.vyro.app.entity.OutboxReservaStock;
import com.vyro.app.repository.*;
import com.vyro.app.service.ReservaService;
import com.vyro.app.service.ReservaStockOutboxProcessor;
import com.vyro.app.service.ReservaStockOutboxTxService;
import jakarta.persistence.EntityManager;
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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Casos C y D contra PostgreSQL real (FOR UPDATE + REQUIRES_NEW), con heartbeat/lease
 * configurables para no esperar 5 minutos. Requiere SPRING_DATASOURCE_URL=jdbc:postgresql...
 * No usa rollback de clase: cada caso crea fixtures con sufijo unico.
 */
@SpringBootTest
@ActiveProfiles({"test", "ci"})
@Import(RenovadorInstrumentado.Config.class)
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = "jdbc:postgresql.*")
@TestPropertySource(properties = {
        "vyro.outbox.lease-minutos=1",
        "vyro.outbox.heartbeat-seconds=1"
})
class PostgresOutboxHeartbeatConcurrenciaTest {

    @Autowired private PlatformTransactionManager txManager;
    @Autowired private ReservaService reservaService;
    @Autowired private ReservaStockOutboxProcessor outboxProcessor;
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
        renovador.antesDeReservar = null;
        renovador.despuesDeTx = null;
        fx = new OutboxPruebaFixture(txManager, reservaService, rolRepo, usuarioRepo, clienteRepo,
                modeloRepo, tallaRepo, colorRepo, varianteRepo, inventarioRepo, movimientoRepo,
                pedidoRepo, outboxRepo);
    }

    @Test
    @DisplayName("PG C: FOR UPDATE durante pedido mas largo que heartbeat bloquea reclamo concurrente sin deadlock")
    void pgPedidoLargoBloqueaReclamoConcurrenteConHeartbeatCorto() throws Exception {
        com.vyro.app.entity.Usuario u = fx.crearUsuario("PGHBC");
        OutboxPruebaFixture.VarianteStock vs = fx.crearVarianteYStock(u, "PGHBC", 5);
        OutboxPruebaFixture.PedidoCtx p = fx.crearPedido(u, vs.varianteId(), 5);
        Long outboxId = fx.crearOutbox(u, vs);

        CountDownLatch enLock = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        AtomicBoolean primero = new AtomicBoolean(true);
        AtomicBoolean protegida = new AtomicBoolean(false);

        renovador.antesDeReservar = ev -> {
            if (!outboxId.equals(ev.outboxId()) || !primero.compareAndSet(true, false)) return;
            protegida.set(outboxTxService.estaFilaProtegida(outboxId));
            enLock.countDown();
            try {
                // 2,5 s > 2 latidos de 1 s, reteniendo SELECT ... FOR UPDATE en PostgreSQL.
                assertThat(liberar.await(2500, TimeUnit.MILLISECONDS)).isTrue();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<ReservaStockOutboxProcessor.ResultadoOutbox> workerA = pool.submit(
                () -> outboxProcessor.procesarOutbox(outboxId, "PG_TEST_C_A"));
        Future<Boolean> workerB = pool.submit(() -> {
            enLock.await(15, TimeUnit.SECONDS);
            Thread.yield();
            // Mientras A sostiene FOR UPDATE, este UPDATE de reclamado espera en PostgreSQL.
            try {
                return outboxTxService.reclamar(outboxId, "PG_TEST_C_B") != null;
            } catch (Exception e) {
                return false;
            }
        });

        assertThat(enLock.await(15, TimeUnit.SECONDS)).isTrue();
        assertThat(protegida).isTrue();
        assertThat(outboxTxService.estaFilaProtegida(outboxId)).isTrue();
        liberar.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(45, TimeUnit.SECONDS)).isTrue();

        assertThat(workerA.get()).isEqualTo(ReservaStockOutboxProcessor.ResultadoOutbox.PROCESADO);
        assertThat(workerB.get()).as("B no debe reclamar tras commit de A con lease refrescado").isFalse();
        assertThat(fx.reservadoActivoDetalle(p.detalleId())).isEqualTo(5);
        OutboxReservaStock out = fx.outbox(outboxId);
        assertThat(out.getEstado()).isEqualTo("PROCESADO");
        assertThat(out.getClaimToken()).isNull();
        assertThat(outboxTxService.estaFilaProtegida(outboxId)).isFalse();
        assertThat(transaccionesActivasEnPg()).isZero();
    }

    @Test
    @DisplayName("PG D: pedidos en REQUIRES_NEW; perdida de propiedad frena el lote y conserva terminados")
    void pgPerdidaPropiedadDetieneSiguientesPedidosSinTxGlobal() {
        com.vyro.app.entity.Usuario u = fx.crearUsuario("PGHBD");
        OutboxPruebaFixture.VarianteStock v1 = fx.crearVarianteYStock(u, "PGHBD1", 3);
        OutboxPruebaFixture.VarianteStock v2 = fx.crearVarianteYStock(u, "PGHBD2", 3);
        OutboxPruebaFixture.VarianteStock v3 = fx.crearVarianteYStock(u, "PGHBD3", 3);
        OutboxPruebaFixture.PedidoCtx p1 = fx.crearPedido(u, v1.varianteId(), 2);
        OutboxPruebaFixture.PedidoCtx p2 = fx.crearPedido(u, v2.varianteId(), 2);
        OutboxPruebaFixture.PedidoCtx p3 = fx.crearPedido(u, v3.varianteId(), 2);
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
                tokenA.set(ev.claimToken());
                // Tx del pedido ya commito: no hay lock de fila y otro worker puede reclamar.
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
        assertThat(pedidosConfirmados).hasSize(1);
        assertThat(fx.reservadoActivoDetalle(p1.detalleId())).isZero();
        assertThat(fx.reservadoActivoDetalle(p2.detalleId())).isZero();
        assertThat(fx.reservadoActivoDetalle(p3.detalleId())).isZero();
        OutboxReservaStock out = fx.outbox(outboxId);
        assertThat(out.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(out.getClaimToken()).isEqualTo(tokenB.get());
        assertThat(outboxTxService.marcarProcesado(outboxId, tokenA.get())).isFalse();
        assertThat(outboxTxService.marcarFallido(outboxId, tokenA.get(), "token antiguo")).isFalse();
        // El nuevo dueno puede cerrar el evento (deja la BD limpia para siguientes lotes).
        assertThat(outboxTxService.marcarProcesado(outboxId, tokenB.get())).isTrue();
        assertThat(fx.outbox(outboxId).getEstado()).isEqualTo("PROCESADO");
    }

    private int transaccionesActivasEnPg() {
        var q = entityManager.createNativeQuery(
                "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() " +
                        "AND state = 'active' AND pid <> pg_backend_pid()");
        return ((Number) q.getSingleResult()).intValue();
    }
}
