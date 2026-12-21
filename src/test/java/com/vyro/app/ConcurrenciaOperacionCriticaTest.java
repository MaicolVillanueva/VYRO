package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.service.CompraService;
import com.vyro.app.service.MaterialService;
import com.vyro.app.service.ProduccionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:vyro_concurrencia_critica;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConcurrenciaOperacionCriticaTest {

    @Autowired private MaterialService materialService;
    @Autowired private CompraService compraService;
    @Autowired private ProduccionService produccionService;

    @Autowired private ProveedorRepository proveedorRepo;
    @Autowired private MaterialRepository materialRepo;
    @Autowired private InventarioMaterialRepository inventarioMaterialRepo;
    @Autowired private MovimientoMaterialRepository movimientoMaterialRepo;
    @Autowired private OrdenCompraRepository ordenCompraRepo;
    @Autowired private DetalleOrdenCompraRepository detalleOrdenCompraRepo;
    @Autowired private RecepcionCompraRepository recepcionCompraRepo;
    @Autowired private UnidadMedidaRepository unidadRepo;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private RolRepository rolRepo;
    @Autowired private ConsumoMaterialLoteRepository consumoRepo;
    @Autowired private LoteProduccionRepository loteRepo;
    @Autowired private DetalleOrdenProduccionRepository detalleOpRepo;
    @Autowired private OrdenProduccionRepository ordenProduccionRepo;
    @Autowired private FichaTecnicaRepository fichaRepo;
    @Autowired private ProductoVarianteRepository varianteRepo;
    @Autowired private ModeloRepository modeloRepo;
    @Autowired private TallaRepository tallaRepo;
    @Autowired private ColorRepository colorRepo;
    @Autowired private PlatformTransactionManager txManager;

    @BeforeEach
    void limpiar() {
        tx().executeWithoutResult(s -> {
            consumoRepo.deleteAll();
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
            recepcionCompraRepo.deleteAll();
            detalleOrdenCompraRepo.deleteAll();
            ordenCompraRepo.deleteAll();
            materialRepo.deleteAll();
            unidadRepo.deleteAll();
            usuarioRepo.deleteAll();
            rolRepo.deleteAll();
            proveedorRepo.deleteAll();
        });
    }

    private TransactionTemplate tx() { return new TransactionTemplate(txManager); }

    private Usuario crearUsuario(String nombre) {
        return tx().execute(s -> {
            Rol rol = rolRepo.findByNombre("ADMIN").orElseGet(() -> {
                Rol r = new Rol();
                r.setNombre("ADMIN");
                r.setDescripcion("Admin");
                r.setEstado(true);
                return rolRepo.save(r);
            });
            Usuario u = new Usuario();
            u.setNombres("U");
            u.setApellidos("T");
            u.setNombreUsuario(nombre);
            u.setCorreo(nombre + "@vyro.local");
            u.setPasswordHash("x");
            u.setRol(rol);
            u.setEstado(true);
            return usuarioRepo.save(u);
        });
    }

    private Material crearMaterialConStock(String codigo, String stock, String costo) {
        return tx().execute(s -> {
            UnidadMedida um = new UnidadMedida();
            um.setNombre("Und " + codigo);
            um.setAbreviatura("u" + codigo.substring(0, 1));
            um.setEstado(true);
            um = unidadRepo.save(um);

            Material m = new Material();
            m.setUnidad(um);
            m.setCodigo(codigo);
            m.setNombre("Mat " + codigo);
            m.setCostoPromedio(new BigDecimal(costo));
            m.setEstado(true);
            m = materialRepo.save(m);

            InventarioMaterial inv = new InventarioMaterial();
            inv.setMaterial(m);
            inv.setStockActual(new BigDecimal(stock));
            inventarioMaterialRepo.save(inv);
            return m;
        });
    }

    @Test
    @DisplayName("Dos movimientos simultaneos sobre el mismo material no descuadran stock")
    void dosMovimientosConcurrentesMismoMaterial() throws Exception {
        Usuario usuario = crearUsuario("concmat");
        Material material = crearMaterialConStock("MAT-CC-1", "10.00000000", "5.00000000");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> task = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    return new IllegalStateException("La barrera de inicio no se liberó a tiempo");
                }
                try {
                    materialService.registrarMovimiento(material.getIdMaterial(), "SALIDA_PRODUCCION", new BigDecimal("6"),
                            "concurrencia", "PRUEBA", 99, usuario.getNombreUsuario());
                    return null;
                } catch (Exception e) {
                    return e;
                }
            };

            Future<Exception> f1 = pool.submit(task);
            Future<Exception> f2 = pool.submit(task);

            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();

            Exception r1 = f1.get(15, TimeUnit.SECONDS);
            Exception r2 = f2.get(15, TimeUnit.SECONDS);

            List<Exception> errores = java.util.stream.Stream.of(r1, r2).filter(java.util.Objects::nonNull).toList();
            assertThat(errores).hasSize(1);
            assertThat(errores.get(0)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Stock insuficiente");
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        InventarioMaterial inv = tx().execute(s -> inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial()).orElseThrow());
        assertThat(inv.getStockActual()).isEqualByComparingTo("4.00000000");
        long movimientos = tx().execute(s -> movimientoMaterialRepo.count());
        assertThat(movimientos).isEqualTo(1);
    }

    @Test
    @DisplayName("Dos recepciones simultaneas no exceden la cantidad pendiente")
    void dosRecepcionesConcurrentesNoSobreReciben() throws Exception {
        Usuario usuario = crearUsuario("concrec");
        Material material = crearMaterialConStock("MAT-CC-2", "0.00000000", "5.00000000");
        Integer idProveedor = tx().execute(s -> {
            Proveedor p = new Proveedor();
            p.setRazonSocial("Prov CC");
            p.setRuc("20999999991");
            p.setEstado(true);
            return proveedorRepo.save(p).getIdProveedor();
        });

        compraService.crearOrdenCompra(idProveedor, LocalDate.now().plusDays(2), "OC CC",
                List.of(material.getIdMaterial()), List.of(new BigDecimal("5")),
                List.of(new BigDecimal("10.00")), usuario.getNombreUsuario());
        Integer ocId = tx().execute(s -> ordenCompraRepo.findTopByOrderByIdOrdenCompraDesc().orElseThrow().getIdOrdenCompra());
        Integer detId = tx().execute(s -> detalleOrdenCompraRepo.findAll().stream()
                .filter(d -> d.getOrdenCompra().getIdOrdenCompra().equals(ocId))
                .findFirst().orElseThrow().getIdDetalleCompra());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> task = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    return new IllegalStateException("La barrera de inicio no se liberó a tiempo");
                }
                try {
                    compraService.registrarRecepcion(ocId, "FAC-CC", "concurrente",
                            List.of(detId), List.of("5"), usuario.getNombreUsuario());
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
            assertThat(errores.get(0).getMessage()).satisfiesAnyOf(
                    msg -> assertThat(msg).contains("solo faltan"),
                    msg -> assertThat(msg).contains("ya está"),
                    msg -> assertThat(msg).contains("recibida"));
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        InventarioMaterial inv = tx().execute(s -> inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial()).orElseThrow());
        assertThat(inv.getStockActual()).isEqualByComparingTo("5.00000000");
        OrdenCompra oc = tx().execute(s -> ordenCompraRepo.findById(ocId).orElseThrow());
        assertThat(oc.getEstado()).isEqualTo("RECIBIDA");
        long movimientos = tx().execute(s -> movimientoMaterialRepo.count());
        assertThat(movimientos).isEqualTo(1);
    }

    @Test
    @DisplayName("Dos confirmaciones simultaneas del mismo consumo no duplican movimientos")
    void dosConfirmacionesConcurrentesMismoConsumo() throws Exception {
        Usuario usuario = crearUsuario("conccons");
        // Stock inicial 10; se entregaron 5 al lote; consumo real 6 y merma 0 => salida adicional 1.
        Material material = crearMaterialConStock("MAT-CC-3", "10.00000000", "4.00000000");

        Long consumoId = tx().execute(s -> {
            Modelo modelo = new Modelo();
            modelo.setCodigo("MOD-CC-1");
            modelo.setNombre("Modelo CC");
            modelo.setPrecioBase(new BigDecimal("20"));
            modelo.setBasePrecioVenta("PAR");
            modelo.setEstado(true);
            modelo = modeloRepo.save(modelo);

            FichaTecnica ficha = new FichaTecnica();
            ficha.setModelo(modelo);
            ficha.setVersion(1);
            ficha.setObservacion("Ficha CC");
            ficha.setCostoManoObraPorPar(BigDecimal.ZERO);
            ficha.setOtrosGastosPorPar(BigDecimal.ZERO);
            ficha.setEstado(true);
            ficha = fichaRepo.save(ficha);

            Talla talla = new Talla();
            talla.setNombre("42");
            talla.setOrden(42);
            talla.setEstado(true);
            talla = tallaRepo.save(talla);

            Color color = new Color();
            color.setNombre("NEGRO-CC");
            color.setCodigoHex("#000001");
            color.setEstado(true);
            color = colorRepo.save(color);

            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo);
            variante.setTalla(talla);
            variante.setColor(color);
            variante.setCodigoSku("SKU-CC-1");
            variante.setEstado(true);
            variante = varianteRepo.save(variante);

            OrdenProduccion op = new OrdenProduccion();
            op.setCodigo("OP-CC-1");
            op.setUsuario(usuario);
            op.setEstado("EN_PRODUCCION");
            op = ordenProduccionRepo.save(op);

            DetalleOrdenProduccion det = new DetalleOrdenProduccion();
            det.setOrdenProduccion(op);
            det.setVariante(variante);
            det.setFicha(ficha);
            det.setCantidadSolicitada(12);
            det.setCantidadProducida(0);
            det.setCantidadPendiente(12);
            det.setEstado("PENDIENTE");
            det = detalleOpRepo.save(det);

            LoteProduccion lote = new LoteProduccion();
            lote.setDetalleOp(det);
            lote.setCodigo("LOT-CC-1");
            lote.setCantidadProgramada(12);
            lote.setCantidadIniciada(12);
            lote.setEstado("EN_PRODUCCION");
            lote.setCostoManoObraPorPar(BigDecimal.ZERO);
            lote.setOtrosGastosPorPar(BigDecimal.ZERO);
            lote = loteRepo.save(lote);

            ConsumoMaterialLote c = new ConsumoMaterialLote();
            c.setLote(lote);
            c.setMaterial(material);
            c.setCantidadPlanificada(new BigDecimal("5.00000000"));
            c.setCantidadEntregada(new BigDecimal("5.00000000"));
            c.setCostoUnitario(new BigDecimal("4.00000000"));
            c.setCostoTotal(new BigDecimal("20.00"));
            c.setEstado("PLANIFICADO");
            c.setConfirmadoManual(false);
            return consumoRepo.save(c).getIdConsumo();
        });
        Integer loteId = tx().execute(s -> consumoRepo.findById(consumoId).orElseThrow().getLote().getIdLote());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> task = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    return new IllegalStateException("La barrera de inicio no se liberó a tiempo");
                }
                try {
                    produccionService.confirmarConsumoReal(loteId, List.of(consumoId),
                            List.of(new BigDecimal("6.00000000")), List.of(new BigDecimal("0.00000000")),
                            "ok", usuario.getNombreUsuario());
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
            assertThat(errores.get(0)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("ya fue confirmado");
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        ConsumoMaterialLote consumo = tx().execute(s -> consumoRepo.findById(consumoId).orElseThrow());
        assertThat(consumo.isConfirmado()).isTrue();
        assertThat(consumo.getCantidadReal()).isEqualByComparingTo("6.00000000");
        assertThat(consumo.getMerma()).isEqualByComparingTo("0.00000000");

        InventarioMaterial inv = tx().execute(s -> inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial()).orElseThrow());
        assertThat(inv.getStockActual()).isEqualByComparingTo("9.00000000");

        List<MovimientoMaterial> movimientos = tx().execute(s -> movimientoMaterialRepo.findAll());
        assertThat(movimientos).hasSize(1);
        assertThat(movimientos.get(0).getTipoMovimiento()).isEqualTo("SALIDA_PRODUCCION_ADICIONAL");
        assertThat(movimientos.get(0).getCantidad()).isEqualByComparingTo("1.00000000");
        assertThat(movimientos.get(0).getMaterial().getIdMaterial()).isEqualTo(material.getIdMaterial());
    }

    @Test
    @DisplayName("Confirmacion con consumo real menor devuelve sobrante al inventario")
    void confirmacionConDevolucionRegistraEntrada() throws Exception {
        Usuario usuario = crearUsuario("concdev");
        // Stock inicial 10; se entregaron 5 al lote; consumo real 3 y merma 0 => devolución 2.
        Material material = crearMaterialConStock("MAT-CC-DEV", "10.00000000", "4.00000000");

        Long consumoId = tx().execute(s -> {
            Modelo modelo = new Modelo();
            modelo.setCodigo("MOD-CC-DEV");
            modelo.setNombre("Modelo CC Dev");
            modelo.setPrecioBase(new BigDecimal("20"));
            modelo.setBasePrecioVenta("PAR");
            modelo.setEstado(true);
            modelo = modeloRepo.save(modelo);

            FichaTecnica ficha = new FichaTecnica();
            ficha.setModelo(modelo);
            ficha.setVersion(1);
            ficha.setObservacion("Ficha CC Dev");
            ficha.setCostoManoObraPorPar(BigDecimal.ZERO);
            ficha.setOtrosGastosPorPar(BigDecimal.ZERO);
            ficha.setEstado(true);
            ficha = fichaRepo.save(ficha);

            Talla talla = new Talla();
            talla.setNombre("41");
            talla.setOrden(41);
            talla.setEstado(true);
            talla = tallaRepo.save(talla);

            Color color = new Color();
            color.setNombre("AZUL-CC");
            color.setCodigoHex("#0000FF");
            color.setEstado(true);
            color = colorRepo.save(color);

            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo);
            variante.setTalla(talla);
            variante.setColor(color);
            variante.setCodigoSku("SKU-CC-DEV");
            variante.setEstado(true);
            variante = varianteRepo.save(variante);

            OrdenProduccion op = new OrdenProduccion();
            op.setCodigo("OP-CC-DEV");
            op.setUsuario(usuario);
            op.setEstado("EN_PRODUCCION");
            op = ordenProduccionRepo.save(op);

            DetalleOrdenProduccion det = new DetalleOrdenProduccion();
            det.setOrdenProduccion(op);
            det.setVariante(variante);
            det.setFicha(ficha);
            det.setCantidadSolicitada(12);
            det.setCantidadProducida(0);
            det.setCantidadPendiente(12);
            det.setEstado("PENDIENTE");
            det = detalleOpRepo.save(det);

            LoteProduccion lote = new LoteProduccion();
            lote.setDetalleOp(det);
            lote.setCodigo("LOT-CC-DEV");
            lote.setCantidadProgramada(12);
            lote.setCantidadIniciada(12);
            lote.setEstado("EN_PRODUCCION");
            lote.setCostoManoObraPorPar(BigDecimal.ZERO);
            lote.setOtrosGastosPorPar(BigDecimal.ZERO);
            lote = loteRepo.save(lote);

            ConsumoMaterialLote c = new ConsumoMaterialLote();
            c.setLote(lote);
            c.setMaterial(material);
            c.setCantidadPlanificada(new BigDecimal("5.00000000"));
            c.setCantidadEntregada(new BigDecimal("5.00000000"));
            c.setCostoUnitario(new BigDecimal("4.00000000"));
            c.setCostoTotal(new BigDecimal("20.00"));
            c.setEstado("PLANIFICADO");
            c.setConfirmadoManual(false);
            return consumoRepo.save(c).getIdConsumo();
        });
        Integer loteId = tx().execute(s -> consumoRepo.findById(consumoId).orElseThrow().getLote().getIdLote());

        produccionService.confirmarConsumoReal(loteId, List.of(consumoId),
                List.of(new BigDecimal("3.00000000")), List.of(new BigDecimal("0.00000000")),
                "sobrante", usuario.getNombreUsuario());

        ConsumoMaterialLote consumo = tx().execute(s -> consumoRepo.findById(consumoId).orElseThrow());
        assertThat(consumo.isConfirmado()).isTrue();
        assertThat(consumo.getCantidadReal()).isEqualByComparingTo("3.00000000");
        assertThat(consumo.getCantidadDevuelta()).isEqualByComparingTo("2.00000000");
        assertThat(consumo.getMerma()).isEqualByComparingTo("0.00000000");

        InventarioMaterial inv = tx().execute(s -> inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial()).orElseThrow());
        assertThat(inv.getStockActual()).isEqualByComparingTo("12.00000000");

        List<MovimientoMaterial> movimientos = tx().execute(s -> movimientoMaterialRepo.findAll());
        assertThat(movimientos).hasSize(1);
        assertThat(movimientos.get(0).getTipoMovimiento()).isEqualTo("ENTRADA_DEVOLUCION_PRODUCCION");
        assertThat(movimientos.get(0).getCantidad()).isEqualByComparingTo("2.00000000");
        assertThat(movimientos.get(0).getMaterial().getIdMaterial()).isEqualTo(material.getIdMaterial());
    }
}


