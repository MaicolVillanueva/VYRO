package com.vyro.app;

import com.vyro.app.entity.OutboxReservaStock;
import com.vyro.app.repository.*;
import com.vyro.app.service.ReservaService;
import com.vyro.app.service.ReservaStockOutboxProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * E: el pool de heartbeats es compartido/acotado y no deja tareas ni hilos activos tras el cierre.
 * Contexto propio (@DirtiesContext) porque apaga deliberadamente el pool del processor.
 */
@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:vyro_outbox_close;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "vyro.outbox.lease-minutos=1",
        "vyro.outbox.heartbeat-seconds=1"
})
class OutboxHeartbeatCierreTest {

    @Autowired private PlatformTransactionManager txManager;
    @Autowired private ReservaService reservaService;
    @Autowired private ReservaStockOutboxProcessor outboxProcessor;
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
    @DisplayName("E: heartbeat acotado (sin hilo por evento) y sin tareas/hilos activos tras cierre")
    void sinHeartbeatsActivosNiAntiguosTrasCierre() throws Exception {
        Field campo = ReservaStockOutboxProcessor.class.getDeclaredField("leaseHeartbeatPool");
        campo.setAccessible(true);
        ScheduledThreadPoolExecutor pool = (ScheduledThreadPoolExecutor) campo.get(outboxProcessor);
        assertThat(pool.getCorePoolSize()).isLessThanOrEqualTo(2);

        com.vyro.app.entity.Usuario u = fx.crearUsuario("HBE");
        // 4 eventos sin pedidos: se marca PROCESADO sin crear hilos por evento.
        for (int i = 0; i < 4; i++) {
            OutboxPruebaFixture.VarianteStock vs = fx.crearVarianteYStock(u, "HBE" + i, 1);
            Long outboxId = fx.crearOutbox(u, vs);
            assertThat(outboxProcessor.procesarOutbox(outboxId, "TEST_E"))
                    .isEqualTo(ReservaStockOutboxProcessor.ResultadoOutbox.PROCESADO);
            assertThat(hilosHeartbeatVivos()).isLessThanOrEqualTo(2);
            // Las tareas programadas quedan canceladas al cerrar cada evento (cancel(false)).
            assertThat(pool.getQueue().stream().allMatch(t -> t instanceof java.util.concurrent.ScheduledFuture<?> f && f.isCancelled()))
                    .as("toda tarea de heartbeat pendiente debe estar cancelada").isTrue();
        }

        Method shutdown = ReservaStockOutboxProcessor.class.getDeclaredMethod("shutdownHeartbeatPool");
        shutdown.setAccessible(true);
        shutdown.invoke(outboxProcessor);

        assertThat(pool.isShutdown()).isTrue();
        assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        assertThat(pool.getActiveCount()).isZero();
        assertThat(pool.getQueue().isEmpty()).isTrue();
        assertThat(hilosHeartbeatVivos()).as("sin hilos viejos de heartbeat tras apagar").isZero();

        // Si el pool ya fue cerrado (shutdown de la app), el procesamiento sigue protegido
        // por lock transaccional/token y no resucita hilos de heartbeat.
        OutboxPruebaFixture.VarianteStock vs = fx.crearVarianteYStock(u, "HBEPOST", 1);
        Long postId = fx.crearOutbox(u, vs);
        assertThat(outboxProcessor.procesarOutbox(postId, "TEST_E_POST"))
                .isEqualTo(ReservaStockOutboxProcessor.ResultadoOutbox.PROCESADO);
        assertThat(hilosHeartbeatVivos()).isZero();
        assertThat(fx.outbox(postId).getEstado()).isEqualTo("PROCESADO");
    }

    private long hilosHeartbeatVivos() {
        return Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.isAlive() && "outbox-lease-heartbeat".equals(t.getName()))
                .count();
    }
}
