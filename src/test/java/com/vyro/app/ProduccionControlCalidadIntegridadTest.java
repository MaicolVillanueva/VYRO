package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.service.ProduccionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:vyro_control_calidad;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class ProduccionControlCalidadIntegridadTest {

    @Autowired private ProduccionService produccionService;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private RolRepository rolRepo;
    @Autowired private ModeloRepository modeloRepo;
    @Autowired private TallaRepository tallaRepo;
    @Autowired private ColorRepository colorRepo;
    @Autowired private ProductoVarianteRepository varianteRepo;
    @Autowired private FichaTecnicaRepository fichaRepo;
    @Autowired private OrdenProduccionRepository ordenProduccionRepo;
    @Autowired private DetalleOrdenProduccionRepository detalleOpRepo;
    @Autowired private LoteProduccionRepository loteRepo;
    @Autowired private ConsumoMaterialLoteRepository consumoRepo;
    @Autowired private ControlCalidadRepository controlCalidadRepo;
    @Autowired private InventarioProductoRepository inventarioProductoRepo;
    @Autowired private MovimientoProductoRepository movimientoProductoRepo;
    @Autowired private MaterialRepository materialRepo;
    @Autowired private UnidadMedidaRepository unidadRepo;
    @Autowired private InventarioMaterialRepository inventarioMaterialRepo;
    @Autowired private MovimientoMaterialRepository movimientoMaterialRepo;
    @Autowired private PlatformTransactionManager txManager;

    @BeforeEach
    void limpiar() {
        tx().executeWithoutResult(s -> {
            controlCalidadRepo.deleteAll();
            consumoRepo.deleteAll();
            movimientoProductoRepo.deleteAll();
            inventarioProductoRepo.deleteAll();
            loteRepo.deleteAll();
            detalleOpRepo.deleteAll();
            ordenProduccionRepo.deleteAll();
            fichaRepo.deleteAll();
            varianteRepo.deleteAll();
            modeloRepo.deleteAll();
            tallaRepo.deleteAll();
            colorRepo.deleteAll();
            movimientoMaterialRepo.deleteAll();
            inventarioMaterialRepo.deleteAll();
            materialRepo.deleteAll();
            unidadRepo.deleteAll();
            usuarioRepo.deleteAll();
            rolRepo.deleteAll();
        });
    }

    private TransactionTemplate tx() { return new TransactionTemplate(txManager); }

    private Usuario crearUsuario(String nombre) {
        return tx().execute(s -> {
            Rol rol = rolRepo.findByNombre("ADMIN").orElseGet(() -> {
                Rol r = new Rol(); r.setNombre("ADMIN"); r.setDescripcion("Admin"); r.setEstado(true);
                return rolRepo.save(r);
            });
            Usuario u = new Usuario();
            u.setNombres("U"); u.setApellidos("T"); u.setNombreUsuario(nombre);
            u.setCorreo(nombre + "@vyro.local"); u.setPasswordHash("x"); u.setRol(rol); u.setEstado(true);
            return usuarioRepo.save(u);
        });
    }

    private Integer crearLoteControlCalidad(Usuario usuario, int solicitada, int programada) {
        return tx().execute(s -> {
            Modelo modelo = new Modelo();
            modelo.setCodigo("MOD-QA-1"); modelo.setNombre("Modelo QA"); modelo.setPrecioBase(new BigDecimal("20"));
            modelo.setBasePrecioVenta("PAR"); modelo.setEstado(true); modelo = modeloRepo.save(modelo);

            Talla talla = new Talla(); talla.setNombre("40"); talla.setOrden(40); talla.setEstado(true); talla = tallaRepo.save(talla);
            Color color = new Color(); color.setNombre("BLANCO-QA"); color.setCodigoHex("#FFFFFF"); color.setEstado(true); color = colorRepo.save(color);

            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo); variante.setTalla(talla); variante.setColor(color);
            variante.setCodigoSku("SKU-QA-1"); variante.setEstado(true); variante = varianteRepo.save(variante);

            InventarioProducto inv = new InventarioProducto();
            inv.setVariante(variante); inv.setStockActual(0); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);

            FichaTecnica ficha = new FichaTecnica();
            ficha.setModelo(modelo); ficha.setVersion(1); ficha.setObservacion("QA"); ficha.setEstado(true);
            ficha.setCostoManoObraPorPar(BigDecimal.ZERO); ficha.setOtrosGastosPorPar(BigDecimal.ZERO);
            ficha = fichaRepo.save(ficha);

            OrdenProduccion op = new OrdenProduccion();
            op.setCodigo("OP-QA-1"); op.setUsuario(usuario); op.setEstado("EN_PRODUCCION");
            op = ordenProduccionRepo.save(op);

            DetalleOrdenProduccion det = new DetalleOrdenProduccion();
            det.setOrdenProduccion(op); det.setVariante(variante); det.setFicha(ficha);
            det.setCantidadSolicitada(solicitada); det.setCantidadProducida(0); det.setCantidadPendiente(solicitada);
            det.setEstado("EN_PRODUCCION"); det = detalleOpRepo.save(det);

            LoteProduccion lote = new LoteProduccion();
            lote.setDetalleOp(det); lote.setCodigo("LOT-QA-1"); lote.setCantidadProgramada(programada);
            lote.setCantidadIniciada(programada); lote.setCantidadTerminada(0);
            lote.setEstado("CONTROL_CALIDAD"); lote.setFechaInicio(LocalDateTime.now());
            lote.setCostoManoObraPorPar(BigDecimal.ZERO); lote.setOtrosGastosPorPar(BigDecimal.ZERO);
            lote = loteRepo.save(lote);
            return lote.getIdLote();
        });
    }

    @Test
    @DisplayName("No permite registrar control de calidad dos veces para el mismo lote")
    void noDuplicaControlCalidad() {
        Usuario usuario = crearUsuario("qa1");
        Integer loteId = crearLoteControlCalidad(usuario, 12, 12);
        Integer varianteId = tx().execute(s -> loteRepo.findById(loteId).orElseThrow().getDetalleOp().getVariante().getIdVariante());
        Integer detalleId = tx().execute(s -> loteRepo.findById(loteId).orElseThrow().getDetalleOp().getIdDetalleOp());

        produccionService.registrarControlCalidad(loteId, 10, 2, 0, null, "ok", usuario.getNombreUsuario());

        assertThatThrownBy(() -> produccionService.registrarControlCalidad(loteId, 10, 2, 0, null, "dup", usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ya tiene un control de calidad registrado");

        LoteProduccion lote = tx().execute(s -> loteRepo.findById(loteId).orElseThrow());
        DetalleOrdenProduccion det = tx().execute(s -> detalleOpRepo.findById(detalleId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long controles = tx().execute(s -> controlCalidadRepo.count());
        long movs = tx().execute(s -> movimientoProductoRepo.count());

        assertThat(lote.getEstado()).isEqualTo("TERMINADO");
        assertThat(lote.getCantidadTerminada()).isEqualTo(10);
        assertThat(det.getCantidadProducida()).isEqualTo(10);
        assertThat(det.getCantidadPendiente()).isEqualTo(2);
        assertThat(inv.getStockActual()).isEqualTo(10);
        assertThat(controles).isEqualTo(1);
        assertThat(movs).isEqualTo(1);
    }

    @Test
    @DisplayName("No permite aprobar mas pares que los pendientes de la orden")
    void noApruebaMasDeLoPendiente() {
        Usuario usuario = crearUsuario("qa2");
        Integer loteId = crearLoteControlCalidad(usuario, 10, 12); // lote programado 12, pero OP solicitada 10
        Integer varianteId = tx().execute(s -> loteRepo.findById(loteId).orElseThrow().getDetalleOp().getVariante().getIdVariante());
        Integer detalleId = tx().execute(s -> loteRepo.findById(loteId).orElseThrow().getDetalleOp().getIdDetalleOp());

        assertThatThrownBy(() -> produccionService.registrarControlCalidad(loteId, 12, 0, 0, null, "x", usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("superan la cantidad pendiente");

        LoteProduccion lote = tx().execute(s -> loteRepo.findById(loteId).orElseThrow());
        DetalleOrdenProduccion det = tx().execute(s -> detalleOpRepo.findById(detalleId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long controles = tx().execute(s -> controlCalidadRepo.count());
        long movs = tx().execute(s -> movimientoProductoRepo.count());

        assertThat(lote.getEstado()).isEqualTo("CONTROL_CALIDAD");
        assertThat(lote.getCantidadTerminada()).isEqualTo(0);
        assertThat(det.getCantidadProducida()).isEqualTo(0);
        assertThat(det.getCantidadPendiente()).isEqualTo(10);
        assertThat(inv.getStockActual()).isEqualTo(0);
        assertThat(controles).isZero();
        assertThat(movs).isZero();
    }

    @Test
    @DisplayName("Dos registros concurrentes de calidad sobre el mismo lote no duplican stock ni produccion")
    void calidadConcurrenteNoDuplica() throws Exception {
        Usuario usuario = crearUsuario("qa3");
        Integer loteId = crearLoteControlCalidad(usuario, 12, 12);
        Integer varianteId = tx().execute(s -> loteRepo.findById(loteId).orElseThrow().getDetalleOp().getVariante().getIdVariante());
        Integer detalleId = tx().execute(s -> loteRepo.findById(loteId).orElseThrow().getDetalleOp().getIdDetalleOp());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> task = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    return new IllegalStateException("La barrera de inicio no se libero a tiempo");
                }
                try {
                    produccionService.registrarControlCalidad(loteId, 12, 0, 0, null, "concurrente", usuario.getNombreUsuario());
                    return null;
                } catch (Exception e) {
                    return e;
                }
            };
            Future<Exception> f1 = pool.submit(task);
            Future<Exception> f2 = pool.submit(task);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception r1 = f1.get(20, TimeUnit.SECONDS);
            Exception r2 = f2.get(20, TimeUnit.SECONDS);
            List<Exception> errores = java.util.stream.Stream.of(r1, r2).filter(java.util.Objects::nonNull).toList();
            assertThat(errores).hasSize(1);
            assertThat(errores.get(0)).isInstanceOf(IllegalArgumentException.class);
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        LoteProduccion lote = tx().execute(s -> loteRepo.findById(loteId).orElseThrow());
        DetalleOrdenProduccion det = tx().execute(s -> detalleOpRepo.findById(detalleId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long controles = tx().execute(s -> controlCalidadRepo.count());
        long movs = tx().execute(s -> movimientoProductoRepo.count());
        assertThat(controles).isEqualTo(1);
        assertThat(movs).isEqualTo(1);
        assertThat(lote.getEstado()).isEqualTo("TERMINADO");
        assertThat(det.getCantidadProducida()).isEqualTo(12);
        assertThat(det.getCantidadPendiente()).isEqualTo(0);
        assertThat(inv.getStockActual()).isEqualTo(12);
    }

    @Test
    @DisplayName("Dos lotes distintos de la misma orden pueden cerrarse en concurrencia sin sobrecontar produccion")
    void dosLotesDistintosMismaOrdenConcurrentes() throws Exception {
        Usuario usuario = crearUsuario("qa4");
        // Una OP con solicitada=12 y dos lotes de 6 en CONTROL_CALIDAD
        record Setup(Integer lote1, Integer lote2, Integer varianteId, Integer detalleId) {}
        Setup setup = tx().execute(s -> {
            Modelo modelo = new Modelo();
            modelo.setCodigo("MOD-QA-2"); modelo.setNombre("Modelo QA2"); modelo.setPrecioBase(new BigDecimal("20"));
            modelo.setBasePrecioVenta("PAR"); modelo.setEstado(true); modelo = modeloRepo.save(modelo);

            Talla talla = new Talla(); talla.setNombre("41"); talla.setOrden(41); talla.setEstado(true); talla = tallaRepo.save(talla);
            Color color = new Color(); color.setNombre("NEGRO-QA2"); color.setCodigoHex("#000000"); color.setEstado(true); color = colorRepo.save(color);

            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo); variante.setTalla(talla); variante.setColor(color);
            variante.setCodigoSku("SKU-QA-2"); variante.setEstado(true); variante = varianteRepo.save(variante);

            InventarioProducto inv = new InventarioProducto();
            inv.setVariante(variante); inv.setStockActual(0); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);

            FichaTecnica ficha = new FichaTecnica();
            ficha.setModelo(modelo); ficha.setVersion(1); ficha.setObservacion("QA2"); ficha.setEstado(true);
            ficha.setCostoManoObraPorPar(BigDecimal.ZERO); ficha.setOtrosGastosPorPar(BigDecimal.ZERO);
            ficha = fichaRepo.save(ficha);

            OrdenProduccion op = new OrdenProduccion();
            op.setCodigo("OP-QA-2"); op.setUsuario(usuario); op.setEstado("EN_PRODUCCION");
            op = ordenProduccionRepo.save(op);

            DetalleOrdenProduccion det = new DetalleOrdenProduccion();
            det.setOrdenProduccion(op); det.setVariante(variante); det.setFicha(ficha);
            det.setCantidadSolicitada(12); det.setCantidadProducida(0); det.setCantidadPendiente(12);
            det.setEstado("EN_PRODUCCION"); det = detalleOpRepo.save(det);

            LoteProduccion lote1 = new LoteProduccion();
            lote1.setDetalleOp(det); lote1.setCodigo("LOT-QA-2A"); lote1.setCantidadProgramada(6);
            lote1.setCantidadIniciada(6); lote1.setCantidadTerminada(0);
            lote1.setEstado("CONTROL_CALIDAD"); lote1.setFechaInicio(LocalDateTime.now());
            lote1.setCostoManoObraPorPar(BigDecimal.ZERO); lote1.setOtrosGastosPorPar(BigDecimal.ZERO);
            lote1 = loteRepo.save(lote1);

            LoteProduccion lote2 = new LoteProduccion();
            lote2.setDetalleOp(det); lote2.setCodigo("LOT-QA-2B"); lote2.setCantidadProgramada(6);
            lote2.setCantidadIniciada(6); lote2.setCantidadTerminada(0);
            lote2.setEstado("CONTROL_CALIDAD"); lote2.setFechaInicio(LocalDateTime.now());
            lote2.setCostoManoObraPorPar(BigDecimal.ZERO); lote2.setOtrosGastosPorPar(BigDecimal.ZERO);
            lote2 = loteRepo.save(lote2);

            return new Setup(lote1.getIdLote(), lote2.getIdLote(), variante.getIdVariante(), det.getIdDetalleOp());
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> t1 = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("La barrera de inicio no se libero a tiempo");
                try {
                    produccionService.registrarControlCalidad(setup.lote1(), 6, 0, 0, null, "lote1", usuario.getNombreUsuario());
                    return null;
                } catch (Exception e) { return e; }
            };
            Callable<Exception> t2 = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("La barrera de inicio no se libero a tiempo");
                try {
                    produccionService.registrarControlCalidad(setup.lote2(), 6, 0, 0, null, "lote2", usuario.getNombreUsuario());
                    return null;
                } catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(t1);
            Future<Exception> f2 = pool.submit(t2);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception e1 = f1.get(20, TimeUnit.SECONDS);
            Exception e2 = f2.get(20, TimeUnit.SECONDS);
            List<Exception> errores = java.util.stream.Stream.of(e1, e2).filter(java.util.Objects::nonNull).toList();
            assertThat(errores).as("Ambos lotes leg?timos deben completarse").isEmpty();
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        DetalleOrdenProduccion det = tx().execute(s -> detalleOpRepo.findById(setup.detalleId()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(setup.varianteId()).orElseThrow());
        LoteProduccion lote1 = tx().execute(s -> loteRepo.findById(setup.lote1()).orElseThrow());
        LoteProduccion lote2 = tx().execute(s -> loteRepo.findById(setup.lote2()).orElseThrow());
        long controles = tx().execute(s -> controlCalidadRepo.count());
        long movs = tx().execute(s -> movimientoProductoRepo.count());

        assertThat(lote1.getEstado()).isEqualTo("TERMINADO");
        assertThat(lote2.getEstado()).isEqualTo("TERMINADO");
        assertThat(controles).isEqualTo(2);
        assertThat(movs).isEqualTo(2);
        assertThat(det.getCantidadProducida()).isEqualTo(12);
        assertThat(det.getCantidadPendiente()).isEqualTo(0);
        assertThat(det.getCantidadProducida()).isLessThanOrEqualTo(det.getCantidadSolicitada());
        assertThat(inv.getStockActual()).isEqualTo(12);
    }
}
