package com.vyro.app;

import com.vyro.app.entity.OutboxReservaStock;
import com.vyro.app.repository.*;
import com.vyro.app.service.ReservaService;
import com.vyro.app.service.ReservaStockOutboxProcessor;
import com.vyro.app.service.ReservaStockOutboxTxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas deterministas (H2) de propiedad, heartbeat, bloqueo transaccional y contadores.
 * Tiempos de lease/heartbeat configurables (1 min / 1 s) para no esperar 5 minutos.
 * Sin hilos por evento ni transaccion global: cada pedido corre en REQUIRES_NEW.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(RenovadorInstrumentado.Config.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:vyro_outbox_hb;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "vyro.outbox.lease-minutos=1",
        "vyro.outbox.heartbeat-seconds=1"
})
class OutboxHeartbeatYContadoresTest {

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

    private OutboxPruebaFixture fx;

    @BeforeEach
    void limpiar() {
        renovador.antesDeReservar = null;
        renovador.despuesDeTx = null;
        fx = new OutboxPruebaFixture(txManager, reservaService, rolRepo, usuarioRepo, clienteRepo,
                modeloRepo, tallaRepo, colorRepo, varianteRepo, inventarioRepo, movimientoRepo,
                pedidoRepo, outboxRepo);
        fx.tx().executeWithoutResult(s -> {
            outboxRepo.deleteAll();
            movimientoRepo.deleteAll();
            reservaRepo.deleteAll();
            pedidoRepo.deleteAll();
            inventarioRepo.deleteAll();
            varianteRepo.deleteAll();
            modeloRepo.deleteAll();
            tallaRepo.deleteAll();
            colorRepo.deleteAll();
            clienteRepo.deleteAll();
            usuarioRepo.deleteAll();
            rolRepo.deleteAll();
        });
    }

    @Test
    @DisplayName("C: pedido mas largo que el heartbeat conserva la propiedad y bloquea reclamo concurrente")
    void pedidoLargoSuperaHeartbeatSinPerderPropiedadNiPermitirReclamo() throws Exception {
        com.vyro.app.entity.Usuario u = fx.crearUsuario("HBC");
        OutboxPruebaFixture.VarianteStock vs = fx.crearVarianteYStock(u, "HBC", 5);
        OutboxPruebaFixture.PedidoCtx p = fx.crearPedido(u, vs.varianteId(), 5);
        Long outboxId = fx.crearOutbox(u, vs);

        CountDownLatch enTxConLock = new CountDownLatch(1);
        CountDownLatch liberarTx = new CountDownLatch(1);
        AtomicReference<String> tokenA = new AtomicReference<>();
        AtomicBoolean filaProtegidaDuranteTx = new AtomicBoolean(false);

        renovador.antesDeReservar = ev -> {
            if (!outboxId.equals(ev.outboxId())) return;
            tokenA.set(ev.claimToken());
            filaProtegidaDuranteTx.set(outboxTxService.estaFilaProtegida(outboxId));
            enTxConLock.countDown();
            try {
                // Bloqueo deliberado dentro de la tx REQUIRES_NEW con FOR UPDATE tomado:
                // 2,5 s > 2 intervalos de heartbeat (1 s), sin sleeps de 5 minutos.
                assertThat(liberarTx.await(2500, TimeUnit.MILLISECONDS)).isTrue();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<ReservaStockOutboxProcessor.ResultadoOutbox> workerA = pool.submit(
                () -> outboxProcessor.procesarOutbox(outboxId, "TEST_C_A"));
        Future<Boolean> workerB = pool.submit(() -> {
            enTxConLock.await(10, TimeUnit.SECONDS);
            try {
                return outboxTxService.reclamar(outboxId, "TEST_C_B") != null;
            } catch (Exception esperaPorLock) {
                // H2 puede agotar su lock-timeout mientras A sostiene FOR UPDATE: equivale a no reclamar.
                return false;
            }
        });

        assertThat(enTxConLock.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(filaProtegidaDuranteTx).isTrue();
        // Mientras A mantiene FOR UPDATE, el heartbeat se omite para no competir ni esperar.
        assertThat(outboxTxService.estaFilaProtegida(outboxId)).isTrue();
        liberarTx.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(20, TimeUnit.SECONDS)).isTrue();

        assertThat(workerA.get()).isEqualTo(ReservaStockOutboxProcessor.ResultadoOutbox.PROCESADO);
        assertThat(workerB.get()).as("otro worker no debe reclamar mientras A tiene lock/lease").isFalse();
        assertThat(fx.reservadoActivoDetalle(p.detalleId())).isEqualTo(5);
        OutboxReservaStock out = fx.outbox(outboxId);
        assertThat(out.getEstado()).isEqualTo("PROCESADO");
        assertThat(out.getClaimToken()).isNull();
        assertThat(outboxTxService.estaFilaProtegida(outboxId)).as("sin proteccion activa tras completar").isFalse();
    }

    @Test
    @DisplayName("D: varios pedidos en REQUIRES_NEW; perdida de propiedad detiene siguientes y conserva terminados")
    void perdidaPropiedadEntrePedidosDetieneSiguientesSinCambiosParciales() {
        com.vyro.app.entity.Usuario u = fx.crearUsuario("HBD");
        OutboxPruebaFixture.VarianteStock v1 = fx.crearVarianteYStock(u, "HBD1", 3);
        OutboxPruebaFixture.VarianteStock v2 = fx.crearVarianteYStock(u, "HBD2", 3);
        OutboxPruebaFixture.VarianteStock v3 = fx.crearVarianteYStock(u, "HBD3", 3);
        OutboxPruebaFixture.PedidoCtx p1 = fx.crearPedido(u, v1.varianteId(), 2);
        OutboxPruebaFixture.PedidoCtx p2 = fx.crearPedido(u, v2.varianteId(), 2);
        OutboxPruebaFixture.PedidoCtx p3 = fx.crearPedido(u, v3.varianteId(), 2);
        Long outboxId = fx.crearOutbox(u, v1);

        List<Integer> pedidosConfirmados = new ArrayList<>();
        AtomicReference<String> tokenA = new AtomicReference<>();
        AtomicReference<String> tokenB = new AtomicReference<>();

        renovador.despuesDeTx = ev -> {
            if (!outboxId.equals(ev.outboxId())) return;
            pedidosConfirmados.add(ev.pedidoId());
            if (p1.pedidoId().equals(ev.pedidoId())) {
                tokenA.set(ev.claimToken());
                // Entre tx REQUIRES_NEW: expira lease y otro worker reclama con token nuevo.
                fx.forzarExpiracionLease(outboxId);
                OutboxReservaStock nuevo = outboxTxService.reclamar(outboxId, "TEST_D_B");
                assertThat(nuevo).isNotNull();
                tokenB.set(nuevo.getClaimToken());
            }
        };

        ReservaStockOutboxProcessor.ResultadoOutbox resultado =
                outboxProcessor.procesarOutbox(outboxId, "TEST_D_A");

        assertThat(resultado).isEqualTo(ReservaStockOutboxProcessor.ResultadoOutbox.PROPIEDAD_PERDIDA);
        assertThat(pedidosConfirmados).containsExactly(p1.pedidoId());
        assertThat(fx.reservadoActivoDetalle(p1.detalleId())).as("pedido terminado en tx propia se conserva").isEqualTo(2);
        assertThat(fx.reservadoActivoDetalle(p2.detalleId())).as("sin cambios parciales en pedido 2").isZero();
        assertThat(fx.reservadoActivoDetalle(p3.detalleId())).as("sin cambios parciales en pedido 3").isZero();
        OutboxReservaStock out = fx.outbox(outboxId);
        assertThat(out.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(out.getClaimToken()).isEqualTo(tokenB.get());
        assertThat(out.getIntentos()).isEqualTo(2);
        assertThat(outboxTxService.marcarProcesado(outboxId, tokenA.get())).as("token antiguo no marca").isFalse();
        assertThat(outboxTxService.marcarFallido(outboxId, tokenA.get(), "intento antiguo")).isFalse();
    }

    @Test
    @DisplayName("F: invariantes de contadores en lote mixto (OK, fallido, no reclamado, propiedad perdida)")
    void invariantesContadoresEnLoteMixto() {
        com.vyro.app.entity.Usuario u = fx.crearUsuario("HBF");
        OutboxPruebaFixture.VarianteStock va = fx.crearVarianteYStock(u, "HBFA", 10);
        OutboxPruebaFixture.VarianteStock vb = fx.crearVarianteYStock(u, "HBFB", 10);
        OutboxPruebaFixture.VarianteStock vc = fx.crearVarianteYStock(u, "HBFC", 10);
        OutboxPruebaFixture.VarianteStock vd = fx.crearVarianteYStock(u, "HBFD", 10);
        OutboxPruebaFixture.PedidoCtx p1 = fx.crearPedido(u, va.varianteId(), 2);
        OutboxPruebaFixture.PedidoCtx p2 = fx.crearPedido(u, vb.varianteId(), 2);
        Long idA = fx.crearOutbox(u, va); // PROCESADO
        Long idC = fx.crearOutbox(u, vc); // NO_RECLAMADO (reclamado externamente antes de su turno)
        Long idB = fx.crearOutbox(u, vb); // FALLIDO (fallo de negocio controlado)
        Long idD = fx.crearOutbox(u, vd); // PROPIEDAD_PERDIDA

        AtomicBoolean falloBInyectado = new AtomicBoolean(false);
        renovador.antesDeReservar = ev -> {
            if (idB.equals(ev.outboxId()) && falloBInyectado.compareAndSet(false, true)) {
                throw new IllegalStateException("fallo de negocio controlado");
            }
        };
        renovador.despuesDeTx = ev -> {
            if (idA.equals(ev.outboxId()) && p1.pedidoId().equals(ev.pedidoId())) {
                // Evento C deja de estar disponible antes de que el lote llegue a el.
                assertThat(outboxTxService.reclamar(idC, "WORKER_EXTERNO")).isNotNull();
            }
            if (idD.equals(ev.outboxId()) && p1.pedidoId().equals(ev.pedidoId())) {
                fx.forzarExpiracionLease(idD);
                assertThat(outboxTxService.reclamar(idD, "WORKER_B")).isNotNull();
            }
        };

        ReservaStockOutboxProcessor.ResumenLote r =
                outboxProcessor.procesarPendientesDetallado("TEST_F");

        assertThat(r.encontrados).isEqualTo(4);
        assertThat(r.encontrados).isEqualTo(r.reclamados + r.noReclamados + r.erroresReclamacion);
        assertThat(r.reclamados).isEqualTo(r.procesadosOk + r.fallidos + r.propiedadPerdida + r.erroresProcesamiento);
        assertThat(r.procesadosOk).isEqualTo(1);
        assertThat(r.fallidos).isEqualTo(1);
        assertThat(r.noReclamados).isEqualTo(1);
        assertThat(r.propiedadPerdida).isEqualTo(1);
        assertThat(r.erroresReclamacion).isZero();
        assertThat(r.erroresProcesamiento).isZero();
        assertThat(fx.outbox(idA).getEstado()).isEqualTo("PROCESADO");
        assertThat(fx.outbox(idB).getEstado()).isEqualTo("FALLIDO");
        assertThat(fx.outbox(idB).getIntentos()).isEqualTo(1);
        assertThat(fx.outbox(idB).getNextAttemptAt()).isNotNull();
        assertThat(fx.outbox(idC).getEstado()).isEqualTo("EN_PROCESO");
        assertThat(fx.outbox(idD).getEstado()).isEqualTo("EN_PROCESO");
        assertThat(fx.reservadoActivoDetalle(p1.detalleId())).isEqualTo(2);
        assertThat(fx.reservadoActivoDetalle(p2.detalleId())).isEqualTo(2);
    }
}
