package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.service.PedidoService;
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
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:vyro_pedido_estado;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class PedidoEstadoConcurrenciaTest {

    @Autowired private PedidoService pedidoService;
    @Autowired private com.vyro.app.service.VentaService ventaService;
    @Autowired private com.vyro.app.service.ReservaService reservaService;
    @Autowired private com.vyro.app.service.CatalogoService catalogoService;
    @Autowired private com.vyro.app.repository.OutboxReservaStockRepository outboxRepo;
    @Autowired private com.vyro.app.service.ReservaStockOutboxProcessor outboxProcessor;
    @Autowired private com.vyro.app.service.ReservaStockOutboxTxService outboxTxService;
    @Autowired private PedidoRepository pedidoRepo;
    @Autowired private ClienteRepository clienteRepo;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private RolRepository rolRepo;
    @Autowired private ModeloRepository modeloRepo;
    @Autowired private TallaRepository tallaRepo;
    @Autowired private ColorRepository colorRepo;
    @Autowired private ProductoVarianteRepository varianteRepo;
    @Autowired private InventarioProductoRepository inventarioProductoRepo;
    @Autowired private MovimientoProductoRepository movimientoProductoRepo;
    @Autowired private ReservaStockProductoRepository reservaRepo;
    @Autowired private PlatformTransactionManager txManager;

    @BeforeEach
    void limpiar() {
        tx().executeWithoutResult(s -> {
            movimientoProductoRepo.deleteAll();
            reservaRepo.deleteAll();
            pedidoRepo.findAll().forEach(p -> p.getDetalles().size());
            pedidoRepo.deleteAll();
            inventarioProductoRepo.deleteAll();
            varianteRepo.deleteAll();
            modeloRepo.deleteAll();
            tallaRepo.deleteAll();
            colorRepo.deleteAll();
            clienteRepo.deleteAll();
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

    private Pedido crearPedidoListoParaEntrega(String sufijo) {
        Usuario usuario = crearUsuario("peduser" + sufijo);
        return tx().execute(s -> {
            Cliente cliente = new Cliente();
            cliente.setNombreRazonSocial("Cliente " + sufijo);
            cliente.setTipoDocumento("DNI");
            cliente.setNumeroDocumento("DOC" + sufijo);
            cliente.setTelefono("999999999");
            cliente.setDireccion("Dir");
            cliente.setEstado(true);
            cliente = clienteRepo.save(cliente);

            Modelo modelo = new Modelo();
            modelo.setCodigo("MOD-PED-" + sufijo);
            modelo.setNombre("Modelo " + sufijo);
            modelo.setPrecioBase(new BigDecimal("20"));
            modelo.setBasePrecioVenta("PAR");
            modelo.setEstado(true);
            modelo = modeloRepo.save(modelo);

            Talla talla = new Talla(); talla.setNombre("40"); talla.setOrden(40); talla.setEstado(true); talla = tallaRepo.save(talla);
            Color color = new Color(); color.setNombre("COLOR-" + sufijo); color.setCodigoHex("#111111"); color.setEstado(true); color = colorRepo.save(color);

            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo); variante.setTalla(talla); variante.setColor(color);
            variante.setCodigoSku("SKU-PED-" + sufijo); variante.setEstado(true); variante = varianteRepo.save(variante);

            InventarioProducto inv = new InventarioProducto();
            inv.setVariante(variante); inv.setStockActual(5); inv.setStockMinimo(0);
            inventarioProductoRepo.save(inv);

            // crear pedido via servicio dentro de tx
            pedidoService.crearPedido(cliente.getIdCliente(), LocalDate.now().plusDays(5), "obs",
                    List.of(variante.getIdVariante()), List.of(5), List.of(new BigDecimal("20.00")), usuario.getNombreUsuario());
            Pedido pedido = pedidoRepo.findAllByOrderByFechaPedidoDesc().get(0);
            return pedido;
        });
    }

    @Test
    @DisplayName("Pedido cancelado no puede entregarse")
    void pedidoCanceladoNoSeEntrega() {
        Pedido pedido = crearPedidoListoParaEntrega("C1");
        tx().executeWithoutResult(s -> pedidoService.cambiarEstado(pedido.getIdPedido(), "CANCELADO"));

        assertThatThrownBy(() -> tx().executeWithoutResult(s ->
                pedidoService.entregarPedido(pedido.getIdPedido(), "peduserC1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cancelado");

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedido.getIdPedido()).orElseThrow());
        assertThat(actualizado.getEstado()).isEqualTo("CANCELADO");
        long movimientos = tx().execute(s -> movimientoProductoRepo.count());
        assertThat(movimientos).isZero();
    }

    @Test
    @DisplayName("Pedido entregado no puede cancelarse")
    void pedidoEntregadoNoSeCancela() {
        Pedido pedido = crearPedidoListoParaEntrega("E1");

        tx().executeWithoutResult(s -> pedidoService.entregarPedido(pedido.getIdPedido(), "peduserE1"));

        assertThatThrownBy(() -> tx().executeWithoutResult(s ->
                pedidoService.cambiarEstado(pedido.getIdPedido(), "CANCELADO")))
                .isInstanceOf(IllegalArgumentException.class);

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedido.getIdPedido()).orElseThrow());
        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
    }

    @Test
    @DisplayName("Dos entregas simultaneas del mismo pedido solo descuentan stock una vez")
    void dosEntregasConcurrentesNoDuplican() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC1");
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedido.getIdPedido()).orElseThrow()
                .getDetalles().get(0).getVariante().getIdVariante());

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
                    pedidoService.entregarPedido(pedido.getIdPedido(), "peduserCONC1");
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
                    .hasMessageContaining("ya fue entregado");
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedido.getIdPedido()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long movimientos = tx().execute(s -> movimientoProductoRepo.count());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado())).count());

        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(inv.getStockActual()).isEqualTo(0);
        assertThat(movimientos).isEqualTo(1);
        assertThat(reservasActivas).isZero();
    }

    @Test
    @DisplayName("Cancelacion y entrega concurrentes no dejan inventario ni reservas inconsistentes")
    void cancelacionYEntregaConcurrentesSonExcluyentes() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC2");
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedido.getIdPedido()).orElseThrow()
                .getDetalles().get(0).getVariante().getIdVariante());
        int stockInicial = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow().getStockActual());

        record Resultado(String accion, Exception error) {}

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Resultado> entregar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    return new Resultado("TIMEOUT", new IllegalStateException("La barrera de inicio no se libero a tiempo (entrega)"));
                }
                try {
                    pedidoService.entregarPedido(pedido.getIdPedido(), "peduserCONC2");
                    return new Resultado("ENTREGADO", null);
                } catch (Exception e) {
                    return new Resultado("ENTREGAR_ERROR", e);
                }
            };
            Callable<Resultado> cancelar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    return new Resultado("TIMEOUT", new IllegalStateException("La barrera de inicio no se libero a tiempo (cancelacion)"));
                }
                try {
                    pedidoService.cambiarEstado(pedido.getIdPedido(), "CANCELADO");
                    return new Resultado("CANCELADO", null);
                } catch (Exception e) {
                    return new Resultado("CANCELAR_ERROR", e);
                }
            };
            Future<Resultado> f1 = pool.submit(entregar);
            Future<Resultado> f2 = pool.submit(cancelar);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();

            Resultado rEntrega = f1.get(20, TimeUnit.SECONDS);
            Resultado rCancel = f2.get(20, TimeUnit.SECONDS);

            assertThat(rEntrega.accion()).isNotEqualTo("TIMEOUT");
            assertThat(rCancel.accion()).isNotEqualTo("TIMEOUT");
            assertThat(List.of(rEntrega, rCancel))
                    .allSatisfy(r -> {
                        if (r.error() != null) {
                            assertThat(r.error()).as("Error inesperado en " + r.accion() + ": " + r.error())
                                    .isInstanceOf(IllegalArgumentException.class);
                            assertThat(r.error().getMessage()).isNotBlank();
                        }
                    });

            boolean entregaOk = "ENTREGADO".equals(rEntrega.accion());
            boolean cancelOk = "CANCELADO".equals(rCancel.accion());
            assertThat(entregaOk ^ cancelOk).as("Debe haber exactamente un resultado exitoso").isTrue();

            if (entregaOk) {
                assertThat(rCancel.accion()).isEqualTo("CANCELAR_ERROR");
                assertThat(rCancel.error()).isInstanceOf(IllegalArgumentException.class);
                assertThat(rCancel.error().getMessage()).contains("entregado");
            } else {
                assertThat(rEntrega.accion()).isEqualTo("ENTREGAR_ERROR");
                assertThat(rEntrega.error()).isInstanceOf(IllegalArgumentException.class);
                assertThat(rEntrega.error().getMessage()).contains("cancelado");
            }
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedido.getIdPedido()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long movSalidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento())).count());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado())).count());

        assertThat(actualizado.getEstado()).isIn("ENTREGADO", "CANCELADO");
        if ("ENTREGADO".equals(actualizado.getEstado())) {
            assertThat(inv.getStockActual()).isEqualTo(stockInicial - 5);
            assertThat(movSalidas).isEqualTo(1);
            assertThat(reservasActivas).isZero();
        } else {
            assertThat(inv.getStockActual()).isEqualTo(stockInicial);
            assertThat(movSalidas).isZero();
            assertThat(reservasActivas).isZero();
        }
    }

    @Test
    @DisplayName("Venta vinculada y cancelacion concurrentes no dejan pedido en estado inconsistente")
    void ventaYPedidoCancelacionConcurrentesSonExcluyentes() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC3");
        Integer pedidoId = pedido.getIdPedido();
        Integer clienteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getCliente().getIdCliente());
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        int stockInicial = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow().getStockActual());

        record Resultado(String accion, Exception error) {}

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Resultado> vender = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    return new Resultado("TIMEOUT", new IllegalStateException("La barrera de inicio no se libero a tiempo (venta)"));
                }
                try {
                    ventaService.registrarVenta(clienteId, pedidoId, "CONTADO", null, "EFECTIVO",
                            new BigDecimal("100.00"), "REF", false,
                            List.of(varianteId), List.of(5), List.of(new BigDecimal("20.00")), "peduserCONC3");
                    return new Resultado("VENDIDO", null);
                } catch (Exception e) {
                    return new Resultado("VENTA_ERROR", e);
                }
            };
            Callable<Resultado> cancelar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) {
                    return new Resultado("TIMEOUT", new IllegalStateException("La barrera de inicio no se libero a tiempo (cancelacion)"));
                }
                try {
                    pedidoService.cambiarEstado(pedidoId, "CANCELADO");
                    return new Resultado("CANCELADO", null);
                } catch (Exception e) {
                    return new Resultado("CANCELAR_ERROR", e);
                }
            };
            Future<Resultado> f1 = pool.submit(vender);
            Future<Resultado> f2 = pool.submit(cancelar);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();

            Resultado rVenta = f1.get(20, TimeUnit.SECONDS);
            Resultado rCancel = f2.get(20, TimeUnit.SECONDS);

            assertThat(rVenta.accion()).isNotEqualTo("TIMEOUT");
            assertThat(rCancel.accion()).isNotEqualTo("TIMEOUT");
            assertThat(List.of(rVenta, rCancel)).allSatisfy(r -> {
                if (r.error() != null) {
                    assertThat(r.error()).as("Error inesperado en " + r.accion() + ": " + r.error())
                            .isInstanceOf(IllegalArgumentException.class);
                    assertThat(r.error().getMessage()).isNotBlank();
                }
            });

            boolean ventaOk = "VENDIDO".equals(rVenta.accion());
            boolean cancelOk = "CANCELADO".equals(rCancel.accion());
            assertThat(ventaOk ^ cancelOk).as("Debe haber exactamente un resultado exitoso").isTrue();

            if (ventaOk) {
                assertThat(rCancel.accion()).isEqualTo("CANCELAR_ERROR");
                assertThat(rCancel.error()).isInstanceOf(IllegalArgumentException.class);
                assertThat(rCancel.error().getMessage())
                        .as("Motivo de rechazo de cancelacion")
                        .contains("entregado");
            } else {
                assertThat(rVenta.accion()).isEqualTo("VENTA_ERROR");
                assertThat(rVenta.error()).isInstanceOf(IllegalArgumentException.class);
                assertThat(rVenta.error().getMessage())
                        .as("Motivo de rechazo de venta")
                        .contains("cancelado");
            }
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long movSalidasVenta = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_VENTA".equals(m.getTipoMovimiento()) && m.getVariante() != null
                        && varianteId.equals(m.getVariante().getIdVariante()))
                .count());
        long movSalidasEntrega = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante() != null
                        && varianteId.equals(m.getVariante().getIdVariante()))
                .count());
        long reservasActivasPedido = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                        && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido()))
                .count());

        assertThat(actualizado.getEstado()).isIn("ENTREGADO", "CANCELADO");
        assertThat(reservasActivasPedido).isZero();
        if ("ENTREGADO".equals(actualizado.getEstado())) {
            assertThat(inv.getStockActual()).isEqualTo(stockInicial - 5);
            assertThat(movSalidasVenta).isEqualTo(1);
            assertThat(movSalidasEntrega).isZero();
        } else {
            assertThat(inv.getStockActual()).isEqualTo(stockInicial);
            assertThat(movSalidasVenta).isZero();
            assertThat(movSalidasEntrega).isZero();
        }
    }

    @Test
    @DisplayName("Dos cancelaciones simultaneas del mismo pedido: solo una aplica y no hay doble liberacion")
    void dosCancelacionesSimultaneasSoloUnaAplica() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC4");
        Integer pedidoId = pedido.getIdPedido();
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        int stockInicial = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow().getStockActual());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> tarea = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try {
                    pedidoService.cambiarEstado(pedidoId, "CANCELADO");
                    return null;
                } catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(tarea);
            Future<Exception> f2 = pool.submit(tarea);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception e1 = f1.get(20, TimeUnit.SECONDS);
            Exception e2 = f2.get(20, TimeUnit.SECONDS);

            List<Exception> errores = java.util.stream.Stream.of(e1, e2).filter(java.util.Objects::nonNull).toList();
            assertThat(errores).as("Exactamente una cancelacion debe fallar").hasSize(1);
            assertThat(errores.get(0)).isInstanceOf(IllegalArgumentException.class);
            assertThat(errores.get(0).getMessage()).containsIgnoringCase("cancelado");
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                        && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long movSalidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento())).count());

        assertThat(actualizado.getEstado()).isEqualTo("CANCELADO");
        assertThat(inv.getStockActual()).isEqualTo(stockInicial);
        assertThat(reservasActivas).isZero();
        assertThat(movSalidas).isZero();
    }

    @Test
    @DisplayName("Dos reservas simultaneas sobre las mismas existencias no reservan mas que el stock")
    void dosReservasSimultaneasNoSobreReservan() throws Exception {
        String suf = "RSCONC";
        Usuario usuario = crearUsuario("rsuser");
        record Ctx(Integer pedido1, Integer pedido2, Integer varianteId, int stock) {}
        Ctx ctx = tx().execute(s -> {
            Cliente c1 = new Cliente(); c1.setTipoDocumento("DNI"); c1.setNumeroDocumento("DNI1"+suf); c1.setNombreRazonSocial("Cli1 " + suf); c1.setTelefono("1"); c1.setEstado(true); c1 = clienteRepo.save(c1);
            Cliente c2 = new Cliente(); c2.setTipoDocumento("DNI"); c2.setNumeroDocumento("DNI2"+suf); c2.setNombreRazonSocial("Cli2 " + suf); c2.setTelefono("2"); c2.setEstado(true); c2 = clienteRepo.save(c2);
            Modelo modelo = new Modelo(); modelo.setCodigo("MOD-" + suf); modelo.setNombre("Modelo " + suf);
            modelo.setPrecioBase(new BigDecimal("20")); modelo.setBasePrecioVenta("PAR"); modelo.setEstado(true); modelo = modeloRepo.save(modelo);
            Talla talla = new Talla(); talla.setNombre("43"); talla.setOrden(43); talla.setEstado(true); talla = tallaRepo.save(talla);
            Color color = new Color(); color.setNombre("AZ-" + suf); color.setCodigoHex("#0000FF"); color.setEstado(true); color = colorRepo.save(color);
            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo); variante.setTalla(talla); variante.setColor(color);
            variante.setCodigoSku("SKU-" + suf); variante.setEstado(true); variante = varianteRepo.save(variante);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(variante); inv.setStockActual(5); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);

            Pedido p1 = new Pedido(); p1.setCliente(c1); p1.setUsuario(usuario); p1.setCodigo("PED-" + suf + "1"); p1.setEstado("PENDIENTE");
            p1.setSubtotal(new BigDecimal("100")); p1.setTotal(new BigDecimal("100"));
            DetallePedido d1 = new DetallePedido(); d1.setVariante(variante); d1.setCantidad(5); d1.setPrecioOriginal(new BigDecimal("20.00000000")); d1.setBasePrecio("PAR"); d1.setPrecioUnitario(new BigDecimal("20.00000000")); d1.setSubtotal(new BigDecimal("100.00")); p1.agregarDetalle(d1);
            p1 = pedidoRepo.save(p1);

            Pedido p2 = new Pedido(); p2.setCliente(c2); p2.setUsuario(usuario); p2.setCodigo("PED-" + suf + "2"); p2.setEstado("PENDIENTE");
            p2.setSubtotal(new BigDecimal("100")); p2.setTotal(new BigDecimal("100"));
            DetallePedido d2 = new DetallePedido(); d2.setVariante(variante); d2.setCantidad(5); d2.setPrecioOriginal(new BigDecimal("20.00000000")); d2.setBasePrecio("PAR"); d2.setPrecioUnitario(new BigDecimal("20.00000000")); d2.setSubtotal(new BigDecimal("100.00")); p2.agregarDetalle(d2);
            p2 = pedidoRepo.save(p2);
            return new Ctx(p1.getIdPedido(), p2.getIdPedido(), variante.getIdVariante(), 5);
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Integer> t1 = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timeout barrera");
                return tx().execute(s -> {
                    Pedido p = pedidoRepo.findById(ctx.pedido1()).orElseThrow();
                    p.getDetalles().forEach(d -> d.getVariante().getIdVariante());
                    return reservaService.reservarPedido(p);
                });
            };
            Callable<Integer> t2 = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timeout barrera");
                return tx().execute(s -> {
                    Pedido p = pedidoRepo.findById(ctx.pedido2()).orElseThrow();
                    p.getDetalles().forEach(d -> d.getVariante().getIdVariante());
                    return reservaService.reservarPedido(p);
                });
            };
            Future<Integer> f1 = pool.submit(t1);
            Future<Integer> f2 = pool.submit(t2);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Integer r1 = f1.get(20, TimeUnit.SECONDS);
            Integer r2 = f2.get(20, TimeUnit.SECONDS);
            assertThat(r1 + r2).isEqualTo(5);
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        Integer det1 = tx().execute(s -> pedidoRepo.findById(ctx.pedido1()).orElseThrow().getDetalles().get(0).getIdDetallePedido());
        Integer det2 = tx().execute(s -> pedidoRepo.findById(ctx.pedido2()).orElseThrow().getDetalles().get(0).getIdDetallePedido());
        int reservadaP1 = tx().execute(s -> reservaService.reservadoActivoDetalle(det1));
        int reservadaP2 = tx().execute(s -> reservaService.reservadoActivoDetalle(det2));
        int stock = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow().getStockActual());
        long reservasActivasVariante = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getVariante() != null
                        && ctx.varianteId().equals(r.getVariante().getIdVariante())).count());
        long activasDetalle1 = tx().execute(s -> reservaRepo.countActivasPorDetalle(det1));
        long activasDetalle2 = tx().execute(s -> reservaRepo.countActivasPorDetalle(det2));

        int cant1 = tx().execute(st -> pedidoRepo.findById(ctx.pedido1()).orElseThrow().getDetalles().get(0).getCantidad());
        int cant2 = tx().execute(st -> pedidoRepo.findById(ctx.pedido2()).orElseThrow().getDetalles().get(0).getCantidad());
        assertThat(ctx.pedido1()).isNotEqualTo(ctx.pedido2());
        assertThat(cant1).isEqualTo(5);
        assertThat(cant2).isEqualTo(5);
        assertThat(ctx.stock()).isEqualTo(5);
        assertThat(reservadaP1 + reservadaP2).isEqualTo(5);
        assertThat(reservadaP1).isIn(0, 5);
        assertThat(reservadaP2).isIn(0, 5);
        assertThat((reservadaP1 == 5 && reservadaP2 == 0) || (reservadaP1 == 0 && reservadaP2 == 5))
                .as("Un pedido debe quedar cubierto y el otro sin stock reservado").isTrue();
        assertThat(reservasActivasVariante).as("Solo debe existir una reserva activa para la variante del escenario").isEqualTo(1);
        assertThat(activasDetalle1).isLessThanOrEqualTo(1);
        assertThat(activasDetalle2).isLessThanOrEqualTo(1);
        assertThat(activasDetalle1 + activasDetalle2).isEqualTo(1);
        assertThat(stock).as("Reservar no descuenta stock fisico").isEqualTo(5);
    }

    @Test
    @DisplayName("Liberacion de reserva ya procesada (pedido entregado) se rechaza con error de negocio")
    void liberacionReservaYaProcesadaRechaza() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC5");
        Integer pedidoId = pedido.getIdPedido();
        pedidoService.entregarPedido(pedidoId, "peduserCONC5");

        Pedido entregado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        assertThat(entregado.getEstado()).isEqualTo("ENTREGADO");

        // reintento de liberacion sobre pedido ya entregado debe fallar
        assertThatThrownBy(() -> reservaService.liberarPedido(pedidoId, "intento invalido"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entregado");

        Pedido despues = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        assertThat(despues.getEstado()).isEqualTo("ENTREGADO");
        assertThat(despues.getEstadoAtencion()).isEqualTo("ENTREGADO");
    }

    @Test
    @DisplayName("Reintento de entrega ya procesada falla con error de negocio y no duplica movimientos")
    void reintentoEntregaYaProcesadaFalla() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC6");
        Integer pedidoId = pedido.getIdPedido();
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        int stockInicial = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow().getStockActual());

        pedidoService.entregarPedido(pedidoId, "peduserCONC6");

        assertThatThrownBy(() -> pedidoService.entregarPedido(pedidoId, "peduserCONC6"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entregado");

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento())).count());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado())).count());

        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(inv.getStockActual()).isEqualTo(stockInicial - 5);
        assertThat(salidas).isEqualTo(1);
        assertThat(reservasActivas).isZero();
    }

    @Test
    @DisplayName("Ingreso de inventario y entrega simultaneos no causan deadlock ni inconsistencia")
    void ingresoInventarioYEntregaSimultaneosSinDeadlock() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC7");
        Integer pedidoId = pedido.getIdPedido();
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        // dejar stock en 0 y sin reservas activas para forzar escenario ingreso+entrega
        tx().executeWithoutResult(s -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow();
            inv.setStockActual(0); inventarioProductoRepo.save(inv);
            reservaRepo.findAll().stream()
                    .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                            && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido()))
                    .forEach(r -> { r.setEstado("LIBERADA"); reservaRepo.save(r); });
            Pedido p = pedidoRepo.findById(pedidoId).orElseThrow();
            p.setEstado("CONFIRMADO"); p.setEstadoAtencion("PENDIENTE_PRODUCCION"); pedidoRepo.save(p);
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> ingreso = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { catalogoService.registrarMovimiento(varianteId, "ENTRADA_AJUSTE", 5, "Ingreso test", "peduserCONC7"); return null; }
                catch (Exception e) { return e; }
            };
            Callable<Exception> entrega = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { pedidoService.entregarPedido(pedidoId, "peduserCONC7"); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(ingreso);
            Future<Exception> f2 = pool.submit(entrega);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eIngreso = f1.get(30, TimeUnit.SECONDS);
            Exception eEntrega = f2.get(30, TimeUnit.SECONDS);

            assertThat(eIngreso).as("El ingreso de inventario no debe fallar").isNull();
            if (eEntrega != null) {
                assertThat(eEntrega).isInstanceOf(IllegalArgumentException.class);
                assertThat(eEntrega.getMessage()).satisfiesAnyOf(
                        m -> assertThat(m).containsIgnoringCase("cubierto"),
                        m -> assertThat(m).containsIgnoringCase("reserv"),
                        m -> assertThat(m).containsIgnoringCase("entregado"));
            }
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante() != null && varianteId.equals(m.getVariante().getIdVariante())).count());
        long entradas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "ENTRADA_AJUSTE".equals(m.getTipoMovimiento()) && m.getVariante() != null && varianteId.equals(m.getVariante().getIdVariante())).count());
        long reservasActivasPedido = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido())).count());

        assertThat(entradas).as("Ingreso no debe duplicarse").isEqualTo(1);
        assertThat(salidas).as("A lo sumo una entrega real").isLessThanOrEqualTo(1);
        if ("ENTREGADO".equals(actualizado.getEstado())) {
            assertThat(inv.getStockActual()).isEqualTo(0);
            assertThat(salidas).isEqualTo(1);
            assertThat(reservasActivasPedido).isZero();
        } else {
            // entrega no procedio (ej. no cubierto en la ventana de carrera): stock ingresado queda intacto
            assertThat(inv.getStockActual()).isEqualTo(5);
            assertThat(salidas).isZero();
            assertThat(actualizado.getEstado()).isNotEqualTo("CANCELADO");
            // si la renovacion post-commit ya corrio, la reserva debe ser coherente; si no, no debe haber sobre-reserva
            assertThat(reservasActivasPedido).isLessThanOrEqualTo(1);
        }
    }

    @Test
    @DisplayName("Ingreso de inventario y cancelacion simultaneos no causan deadlock ni reservas fantasma")
    void ingresoInventarioYCancelacionSimultaneosSinDeadlock() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC8");
        Integer pedidoId = pedido.getIdPedido();
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        // sin stock ni reservas activas; pedido pendiente
        tx().executeWithoutResult(s -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow();
            inv.setStockActual(0); inventarioProductoRepo.save(inv);
            reservaRepo.findAll().stream()
                    .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                            && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido()))
                    .forEach(r -> { r.setEstado("LIBERADA"); reservaRepo.save(r); });
            Pedido p = pedidoRepo.findById(pedidoId).orElseThrow();
            p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION"); pedidoRepo.save(p);
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> ingreso = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { catalogoService.registrarMovimiento(varianteId, "ENTRADA_AJUSTE", 5, "Ingreso test", "peduserCONC8"); return null; }
                catch (Exception e) { return e; }
            };
            Callable<Exception> cancelacion = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { pedidoService.cambiarEstado(pedidoId, "CANCELADO"); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(ingreso);
            Future<Exception> f2 = pool.submit(cancelacion);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eIngreso = f1.get(30, TimeUnit.SECONDS);
            Exception eCancel = f2.get(30, TimeUnit.SECONDS);

            assertThat(eIngreso).as("Ingreso no debe fallar").isNull();
            // cancelacion puede fallar solo si ya fue entregado (no ocurre en este escenario)
            if (eCancel != null) {
                assertThat(eCancel).isInstanceOf(IllegalArgumentException.class);
            }
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long reservasActivasPedido = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante() != null && varianteId.equals(m.getVariante().getIdVariante())).count());
        long entradas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "ENTRADA_AJUSTE".equals(m.getTipoMovimiento()) && m.getVariante() != null && varianteId.equals(m.getVariante().getIdVariante())).count());

        assertThat(entradas).isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(5);
        assertThat(salidas).isZero();
        assertThat(actualizado.getEstado()).isEqualTo("CANCELADO");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("CANCELADO");
        assertThat(reservasActivasPedido).as("Pedido cancelado no debe quedar con reservas activas").isZero();
    }

    @Test
    @DisplayName("Renovacion de reservas y cancelacion simultaneas: pedido termina cancelado sin reservas activas")
    void renovacionReservasYCancelacionSimultaneas() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC9");
        Integer pedidoId = pedido.getIdPedido();
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        // dejar pedido pendiente con stock disponible para que renovacion intente reservar
        tx().executeWithoutResult(s -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow();
            inv.setStockActual(5); inventarioProductoRepo.save(inv);
            reservaRepo.findAll().stream()
                    .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                            && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido()))
                    .forEach(r -> { r.setEstado("LIBERADA"); reservaRepo.save(r); });
            Pedido p = pedidoRepo.findById(pedidoId).orElseThrow();
            p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION"); pedidoRepo.save(p);
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> renovar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { reservaService.renovarReservasPendientes(); return null; }
                catch (Exception e) { return e; }
            };
            Callable<Exception> cancelar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { pedidoService.cambiarEstado(pedidoId, "CANCELADO"); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(renovar);
            Future<Exception> f2 = pool.submit(cancelar);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eRenovar = f1.get(30, TimeUnit.SECONDS);
            Exception eCancelar = f2.get(30, TimeUnit.SECONDS);

            assertThat(eRenovar).as("Renovacion no debe fallar por carrera").isNull();
            assertThat(eCancelar).as("Cancelacion no debe fallar").isNull();
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long reservasActivasPedido = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante() != null && varianteId.equals(m.getVariante().getIdVariante())).count());

        assertThat(actualizado.getEstado()).isEqualTo("CANCELADO");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("CANCELADO");
        assertThat(reservasActivasPedido).isZero();
        assertThat(inv.getStockActual()).isEqualTo(5);
        assertThat(salidas).isZero();
    }

    @Test
    @DisplayName("Renovacion de reservas no revive pedido ya entregado")
    void renovacionReservasNoRevivePedidoEntregado() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC10");
        Integer pedidoId = pedido.getIdPedido();
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        pedidoService.entregarPedido(pedidoId, "peduserCONC10");

        // simular condicion de carrera: renovar despues de entregado (y aunque haya stock)
        tx().executeWithoutResult(s -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow();
            inv.setStockActual(10); inventarioProductoRepo.save(inv);
        });
        reservaService.renovarReservasPendientes();

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        long reservasActivasPedido = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante() != null && varianteId.equals(m.getVariante().getIdVariante())).count());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());

        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("ENTREGADO");
        assertThat(reservasActivasPedido).isZero();
        assertThat(salidas).isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(10); // no se descuenta de nuevo
    }

    @Test
    @DisplayName("Rollback de ingreso no guarda movimiento ni dispara renovacion de reservas")
    void rollbackIngresoNoEjecutaRenovacion() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC11");
        Integer pedidoId = pedido.getIdPedido();
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        tx().executeWithoutResult(s -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow();
            inv.setStockActual(0); inventarioProductoRepo.save(inv);
            reservaRepo.findAll().stream()
                    .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                            && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido()))
                    .forEach(r -> { r.setEstado("LIBERADA"); reservaRepo.save(r); });
            Pedido p = pedidoRepo.findById(pedidoId).orElseThrow();
            p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION"); pedidoRepo.save(p);
        });

        assertThatThrownBy(() -> tx().executeWithoutResult(s -> {
            catalogoService.registrarMovimiento(varianteId, "ENTRADA_AJUSTE", 5, "Ingreso que debe fallar", "peduserCONC11");
            throw new RuntimeException("Fallo controlado antes del commit");
        })).isInstanceOf(RuntimeException.class).hasMessageContaining("Fallo controlado");

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long entradas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "ENTRADA_AJUSTE".equals(m.getTipoMovimiento()) && m.getVariante() != null && varianteId.equals(m.getVariante().getIdVariante())
                        && "Ingreso que debe fallar".equals(m.getMotivo())).count());
        long reservasActivasPedido = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                        && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido())).count());

        assertThat(inv.getStockActual()).as("Stock no debe cambiar si la transaccion falla").isEqualTo(0);
        assertThat(entradas).as("No debe quedar movimiento del ingreso fallido").isZero();
        assertThat(reservasActivasPedido).as("La renovacion no debe ejecutarse tras rollback").isZero();
        assertThat(actualizado.getEstado()).isEqualTo("PENDIENTE");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("PENDIENTE_PRODUCCION");
    }

    @Test
    @DisplayName("Renovacion y entrega simultaneas: pedido no recibe reservas despues de entregado")
    void renovacionYEntregaSimultaneas() throws Exception {
        Pedido pedido = crearPedidoListoParaEntrega("CONC12");
        Integer pedidoId = pedido.getIdPedido();
        Integer varianteId = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow().getDetalles().get(0).getVariante().getIdVariante());
        int stockInicial = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow().getStockActual());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> renovar = () -> { listo.countDown(); if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera"); try { reservaService.renovarReservasPendientes(); return null; } catch (Exception e) { return e; } };
            Callable<Exception> entregar = () -> { listo.countDown(); if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera"); try { pedidoService.entregarPedido(pedidoId, "peduserCONC12"); return null; } catch (Exception e) { return e; } };
            Future<Exception> f1 = pool.submit(renovar);
            Future<Exception> f2 = pool.submit(entregar);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eRenovar = f1.get(30, TimeUnit.SECONDS);
            Exception eEntregar = f2.get(30, TimeUnit.SECONDS);
            assertThat(eRenovar).as("Renovacion no debe fallar").isNull();
            if (eEntregar != null) {
                assertThat(eEntregar).isInstanceOf(IllegalArgumentException.class);
                assertThat(eEntregar.getMessage()).containsIgnoringCase("entregado");
            }
        } finally { pool.shutdown(); assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue(); }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(pedidoId).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(varianteId).orElseThrow());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null && pedidoId.equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream().filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante()!=null && varianteId.equals(m.getVariante().getIdVariante())).count());
        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("ENTREGADO");
        assertThat(reservasActivas).isZero();
        assertThat(salidas).isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(stockInicial - 5);
    }

    @Test
    @DisplayName("Escenario A: ingreso de 5 y entrega simultanea de pedido de 10 (5 reservados)")
    void ingresoYEntregaSimultaneosPedidoParcialmenteReservado() throws Exception {
        String suf = "CONC13";
        Usuario usuario = crearUsuario("peduser" + suf);
        record Ctx(Integer pedidoId, Integer varianteId) {}
        Ctx ctx = tx().execute(s -> {
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("DNI"+suf); c.setNombreRazonSocial("Cliente "+suf); c.setTelefono("0"); c.setEstado(true); c = clienteRepo.save(c);
            Modelo m = new Modelo(); m.setCodigo("MOD-"+suf); m.setNombre("Modelo "+suf); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("44"); t.setOrden(44); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("RO-"+suf); co.setCodigoHex("#110000"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-"+suf); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(5); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            Pedido p = new Pedido(); p.setCliente(c); p.setUsuario(usuario); p.setCodigo("PED-"+suf); p.setEstado("CONFIRMADO"); p.setEstadoAtencion("RESERVA_PARCIAL");
            p.setSubtotal(new BigDecimal("200")); p.setTotal(new BigDecimal("200"));
            DetallePedido d = new DetallePedido(); d.setVariante(v); d.setCantidad(10); d.setPrecioOriginal(new BigDecimal("20.00000000")); d.setBasePrecio("PAR"); d.setPrecioUnitario(new BigDecimal("20.00000000")); d.setSubtotal(new BigDecimal("200.00")); p.agregarDetalle(d);
            p = pedidoRepo.save(p);
            ReservaStockProducto r = new ReservaStockProducto(); r.setDetallePedido(d); r.setVariante(v); r.setCantidad(5); r.setEstado(ReservaStockProducto.ESTADO_ACTIVA); reservaRepo.save(r);
            return new Ctx(p.getIdPedido(), v.getIdVariante());
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> ingreso = () -> { listo.countDown(); if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera"); try { catalogoService.registrarMovimiento(ctx.varianteId(), "ENTRADA_AJUSTE", 5, "Ingreso parcial", "peduser"+suf); return null; } catch (Exception e) { return e; } };
            Callable<Exception> entrega = () -> { listo.countDown(); if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera"); try { pedidoService.entregarPedido(ctx.pedidoId(), "peduser"+suf); return null; } catch (Exception e) { return e; } };
            Future<Exception> f1 = pool.submit(ingreso); Future<Exception> f2 = pool.submit(entrega);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eIngreso = f1.get(30, TimeUnit.SECONDS);
            Exception eEntrega = f2.get(30, TimeUnit.SECONDS);
            assertThat(eIngreso).as("Ingreso no debe fallar").isNull();
            if (eEntrega != null) {
                assertThat(eEntrega).isInstanceOf(IllegalArgumentException.class);
                assertThat(eEntrega.getMessage()).satisfiesAnyOf(
                        m -> assertThat(m).containsIgnoringCase("cubierto"),
                        m -> assertThat(m).containsIgnoringCase("reserva"));
                // La renovacion debe haberse ejecutado automaticamente por AFTER_COMMIT/outbox.
                // Solo se reintenta la entrega (negocio), no la renovacion.
                pedidoService.entregarPedido(ctx.pedidoId(), "peduser"+suf);
            }
        } finally { pool.shutdown(); assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue(); }

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido()!=null && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long reservasConsumidas = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "CONSUMIDA".equals(r.getEstado()) && r.getDetallePedido()!=null && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long entradas = tx().execute(s -> movimientoProductoRepo.findAll().stream().filter(m -> "ENTRADA_AJUSTE".equals(m.getTipoMovimiento()) && m.getVariante()!=null && ctx.varianteId().equals(m.getVariante().getIdVariante()) && "Ingreso parcial".equals(m.getMotivo())).count());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream().filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante()!=null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());

        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("ENTREGADO");
        assertThat(entradas).isEqualTo(1);
        assertThat(salidas).isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(0);
        assertThat(reservasActivas).isZero();
        assertThat(reservasConsumidas).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("AFTER_COMMIT automatico: ingreso crea outbox y renueva reservas sin llamada manual")
    void afterCommitAutomaticoRenuevaReservas() throws Exception {
        Usuario usuario = crearUsuario("autouser");
        record Ctx(Integer pedidoId, Integer varianteId, Integer detalleId) {}
        Ctx ctx = tx().execute(s -> {
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("DNI-AUTO1"); c.setNombreRazonSocial("Cliente AUTO1"); c.setTelefono("1"); c.setEstado(true); c = clienteRepo.save(c);
            Modelo m = new Modelo(); m.setCodigo("MOD-AUTO1"); m.setNombre("Modelo AUTO1"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("55"); t.setOrden(55); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("AU-AUTO1"); co.setCodigoHex("#551111"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-AUTO1"); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(0); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            Pedido p = new Pedido(); p.setCliente(c); p.setUsuario(usuario); p.setCodigo("PED-AUTO1"); p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION");
            p.setSubtotal(new BigDecimal("100")); p.setTotal(new BigDecimal("100"));
            DetallePedido d = new DetallePedido(); d.setVariante(v); d.setCantidad(5); d.setPrecioOriginal(new BigDecimal("20.00000000")); d.setBasePrecio("PAR"); d.setPrecioUnitario(new BigDecimal("20.00000000")); d.setSubtotal(new BigDecimal("100.00")); p.agregarDetalle(d);
            p = pedidoRepo.save(p);
            return new Ctx(p.getIdPedido(), v.getIdVariante(), d.getIdDetallePedido());
        });

        // Acto: ingreso real (commitea y debe disparar AFTER_COMMIT automaticamente)
        catalogoService.registrarMovimiento(ctx.varianteId(), "ENTRADA_AJUSTE", 5, "Ingreso auto after-commit", "autouser");

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        long entradas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "ENTRADA_AJUSTE".equals(m.getTipoMovimiento()) && m.getVariante()!=null && ctx.varianteId().equals(m.getVariante().getIdVariante())
                        && "Ingreso auto after-commit".equals(m.getMotivo())).count());
        int reservada = tx().execute(s -> reservaService.reservadoActivoDetalle(ctx.detalleId()));
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        java.util.List<com.vyro.app.entity.OutboxReservaStock> outboxes = tx().execute(s -> outboxRepo.findAll().stream()
                .filter(o -> ctx.varianteId().equals(o.getIdVariante())).toList());

        assertThat(entradas).as("movimiento de entrada registrado una sola vez").isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(5);
        assertThat(reservada).as("reserva actualizada automaticamente por AFTER_COMMIT/outbox").isEqualTo(5);
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("LISTO_PARA_ENTREGA");
        assertThat(outboxes).isNotEmpty();
        assertThat(outboxes).allMatch(o -> "PROCESADO".equals(o.getEstado()));
    }

    @Test
    @DisplayName("Outbox recovery: evento pendiente se procesa y es idempotente al reprocesar")
    void outboxRecoveryEIdempotencia() throws Exception {
        Usuario usuario = crearUsuario("recouser");
        record Ctx(Integer pedidoId, Integer varianteId, Integer detalleId, Long movimientoId) {}
        Ctx ctx = tx().execute(s -> {
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("DNI-RECO1"); c.setNombreRazonSocial("Cliente RECO1"); c.setTelefono("1"); c.setEstado(true); c = clienteRepo.save(c);
            Modelo m = new Modelo(); m.setCodigo("MOD-RECO1"); m.setNombre("Modelo RECO1"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("56"); t.setOrden(56); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("RE-RECO1"); co.setCodigoHex("#562222"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-RECO1"); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(5); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            Pedido p = new Pedido(); p.setCliente(c); p.setUsuario(usuario); p.setCodigo("PED-RECO1"); p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION");
            p.setSubtotal(new BigDecimal("100")); p.setTotal(new BigDecimal("100"));
            DetallePedido d = new DetallePedido(); d.setVariante(v); d.setCantidad(5); d.setPrecioOriginal(new BigDecimal("20.00000000")); d.setBasePrecio("PAR"); d.setPrecioUnitario(new BigDecimal("20.00000000")); d.setSubtotal(new BigDecimal("100.00")); p.agregarDetalle(d);
            p = pedidoRepo.save(p);
            // Simula ingreso ya confirmado + outbox pendiente (app cayo antes del listener)
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(5); mov.setStockAnterior(0); mov.setStockNuevo(5); mov.setMotivo("Ingreso recovery"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now());
            out = outboxRepo.save(out);
            return new Ctx(p.getIdPedido(), v.getIdVariante(), d.getIdDetallePedido(), mov.getIdMovimientoProducto());
        });

        Long outboxId = tx().execute(s -> outboxRepo.findByIdMovimientoProducto(ctx.movimientoId()).orElseThrow().getIdOutbox());

        // Recuperacion
        outboxProcessor.procesarOutbox(outboxId, "TEST_RECOVERY");

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        int reservada = tx().execute(s -> reservaService.reservadoActivoDetalle(ctx.detalleId()));
        com.vyro.app.entity.OutboxReservaStock outbox = tx().execute(s -> outboxRepo.findById(outboxId).orElseThrow());
        long entradas = tx().execute(s -> movimientoProductoRepo.findAll().stream().filter(m -> m.getIdMovimientoProducto() != null && m.getIdMovimientoProducto().equals(ctx.movimientoId())).count());

        assertThat(entradas).isEqualTo(1);
        assertThat(reservada).isEqualTo(5);
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("LISTO_PARA_ENTREGA");
        assertThat(outbox.getEstado()).isEqualTo("PROCESADO");
        assertThat(outbox.getIntentos()).isGreaterThanOrEqualTo(1);

        // Reproceso/idempotencia: no debe duplicar movimiento ni reserva ni cambiar estado
        outboxProcessor.procesarOutbox(outboxId, "TEST_DUPLICADO");
        int reservada2 = tx().execute(s -> reservaService.reservadoActivoDetalle(ctx.detalleId()));
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido()!=null && ctx.detalleId().equals(r.getDetallePedido().getIdDetallePedido())).count());
        com.vyro.app.entity.OutboxReservaStock outbox2 = tx().execute(s -> outboxRepo.findById(outboxId).orElseThrow());
        assertThat(reservada2).isEqualTo(5);
        assertThat(reservasActivas).isEqualTo(1);
        assertThat(outbox2.getEstado()).isEqualTo("PROCESADO");
    }

    @Test
    @DisplayName("Renovacion por pedido aislada: un pedido fallido no bloquea a los demas")
    void renovacionAisladaPorPedidoContinuaAnteFallo() throws Exception {
        Usuario usuario = crearUsuario("aislouser");
        record Ctx(Integer pedidoOkId, Integer pedidoFailId, Integer detalleOkId) {}
        Ctx ctx = tx().execute(s -> {
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("DNI-AIS1"); c.setNombreRazonSocial("Cliente AIS1"); c.setTelefono("1"); c.setEstado(true); c = clienteRepo.save(c);
            Modelo m = new Modelo(); m.setCodigo("MOD-AIS1"); m.setNombre("Modelo AIS1"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t1 = new Talla(); t1.setNombre("57"); t1.setOrden(57); t1.setEstado(true); t1 = tallaRepo.save(t1);
            Talla t2 = new Talla(); t2.setNombre("58"); t2.setOrden(58); t2.setEstado(true); t2 = tallaRepo.save(t2);
            Color co = new Color(); co.setNombre("AI-AIS1"); co.setCodigoHex("#573333"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante vOk = new ProductoVariante(); vOk.setModelo(m); vOk.setTalla(t1); vOk.setColor(co); vOk.setCodigoSku("SKU-AIS1-OK"); vOk.setEstado(true); vOk = varianteRepo.save(vOk);
            ProductoVariante vFail = new ProductoVariante(); vFail.setModelo(m); vFail.setTalla(t2); vFail.setColor(co); vFail.setCodigoSku("SKU-AIS1-FAIL"); vFail.setEstado(true); vFail = varianteRepo.save(vFail);
            InventarioProducto invOk = new InventarioProducto(); invOk.setVariante(vOk); invOk.setStockActual(5); invOk.setStockMinimo(0); inventarioProductoRepo.save(invOk);
            InventarioProducto invFail = new InventarioProducto(); invFail.setVariante(vFail); invFail.setStockActual(2); invFail.setStockMinimo(0); inventarioProductoRepo.save(invFail);

            Pedido pOk = new Pedido(); pOk.setCliente(c); pOk.setUsuario(usuario); pOk.setCodigo("PED-AIS-OK"); pOk.setEstado("PENDIENTE"); pOk.setEstadoAtencion("PENDIENTE_PRODUCCION");
            pOk.setSubtotal(new BigDecimal("100")); pOk.setTotal(new BigDecimal("100"));
            DetallePedido dOk = new DetallePedido(); dOk.setVariante(vOk); dOk.setCantidad(5); dOk.setPrecioOriginal(new BigDecimal("20.00000000")); dOk.setBasePrecio("PAR"); dOk.setPrecioUnitario(new BigDecimal("20.00000000")); dOk.setSubtotal(new BigDecimal("100.00")); pOk.agregarDetalle(dOk);
            pOk = pedidoRepo.save(pOk);

            Pedido pFail = new Pedido(); pFail.setCliente(c); pFail.setUsuario(usuario); pFail.setCodigo("PED-AIS-FAIL"); pFail.setEstado("PENDIENTE"); pFail.setEstadoAtencion("PENDIENTE_PRODUCCION");
            pFail.setSubtotal(new BigDecimal("40")); pFail.setTotal(new BigDecimal("40"));
            DetallePedido dFail = new DetallePedido(); dFail.setVariante(vFail); dFail.setCantidad(2); dFail.setPrecioOriginal(new BigDecimal("20.00000000")); dFail.setBasePrecio("PAR"); dFail.setPrecioUnitario(new BigDecimal("20.00000000")); dFail.setSubtotal(new BigDecimal("40.00")); pFail.agregarDetalle(dFail);
            pFail = pedidoRepo.save(pFail);
            return new Ctx(pOk.getIdPedido(), pFail.getIdPedido(), dOk.getIdDetallePedido());
        });

        // Renovador controlado: fallo real en pedidoFail dentro de tx REQUIRES_NEW independiente.
        com.vyro.app.service.ReservaPedidoRenovador stub = new com.vyro.app.service.ReservaPedidoRenovador(pedidoRepo, reservaService, outboxTxService, txManager) {
            @Override
            public int renovarPedidoNuevaTxResultado(Integer pedidoId, Long outboxId) {
                if (pedidoId != null && pedidoId.equals(ctx.pedidoFailId())) {
                    TransactionTemplate tpl = new TransactionTemplate(txManager);
                    tpl.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                    tpl.execute(status -> {
                        // cambio parcial que debe revertirse por rollback
                        Pedido p = pedidoRepo.findById(pedidoId).orElseThrow();
                        p.setEstadoAtencion("RESERVA_PARCIAL");
                        pedidoRepo.save(p);
                        throw new RuntimeException("Fallo controlado de prueba para pedido " + pedidoId);
                    });
                }
                return super.renovarPedidoNuevaTxResultado(pedidoId, outboxId);
            }
        };
        com.vyro.app.service.ReservaStockOutboxProcessor processorLocal =
                new com.vyro.app.service.ReservaStockOutboxProcessor(outboxRepo, outboxTxService, stub, pedidoRepo);

        int total = processorLocal.renovarTodosPendientesManual();

        int reservadaOk = tx().execute(s -> reservaService.reservadoActivoDetalle(ctx.detalleOkId()));
        Pedido pedidoOk = tx().execute(s -> pedidoRepo.findById(ctx.pedidoOkId()).orElseThrow());
        Pedido pedidoFail = tx().execute(s -> pedidoRepo.findById(ctx.pedidoFailId()).orElseThrow());
        long reservasFail = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido()!=null && ctx.pedidoFailId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());

        assertThat(reservadaOk).as("pedido sano debe reservarse pese a fallo aislado").isEqualTo(5);
        assertThat(pedidoOk.getEstadoAtencion()).isEqualTo("LISTO_PARA_ENTREGA");
        assertThat(pedidoFail.getEstado()).isEqualTo("PENDIENTE");
        assertThat(pedidoFail.getEstadoAtencion()).as("rollback de tx fallida no debe dejar cambio parcial").isEqualTo("PENDIENTE_PRODUCCION");
        assertThat(reservasFail).isZero();
        assertThat(total).isGreaterThanOrEqualTo(5);
    }

    @Test
    @DisplayName("Outbox claim: solo un worker reclama el mismo evento")
    void outboxSoloUnWorkerReclama() throws Exception {
        Usuario usuario = crearUsuario("claim1");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            Modelo m = new Modelo(); m.setCodigo("MOD-CL1"); m.setNombre("Modelo CL1"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("61"); t.setOrden(61); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("CL-A"); co.setCodigoHex("#616161"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-CL1"); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("claim test"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now()); out.setUpdatedAt(java.time.LocalDateTime.now()); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
            out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox());
        });

        com.vyro.app.entity.OutboxReservaStock c1 = outboxTxService.reclamar(ctx.outboxId(), "worker-A");
        com.vyro.app.entity.OutboxReservaStock c2 = outboxTxService.reclamar(ctx.outboxId(), "worker-B");

        assertThat(c1).isNotNull();
        assertThat(c1.getClaimToken()).isNotBlank();
        assertThat(c2).as("segundo worker no debe reclamar evento ya EN_PROCESO").isNull();
        com.vyro.app.entity.OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(enBd.getClaimToken()).isEqualTo(c1.getClaimToken());
        assertThat(enBd.getIntentos()).isEqualTo(1);
    }

    @Test
    @DisplayName("Outbox: worker antiguo pierde propiedad tras reclamo vencido")
    void outboxWorkerAntiguoPierdePropiedad() throws Exception {
        Usuario usuario = crearUsuario("claim2");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            Modelo m = new Modelo(); m.setCodigo("MOD-CL2"); m.setNombre("Modelo CL2"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("62"); t.setOrden(62); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("CL-B"); co.setCodigoHex("#626262"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-CL2"); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("claim stale"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now()); out.setUpdatedAt(java.time.LocalDateTime.now()); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
            out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox());
        });

        com.vyro.app.entity.OutboxReservaStock c1 = outboxTxService.reclamar(ctx.outboxId(), "worker-A");
        assertThat(c1).isNotNull();
        String tokenA = c1.getClaimToken();

        tx().executeWithoutResult(s -> {
            com.vyro.app.entity.OutboxReservaStock out = outboxRepo.findById(ctx.outboxId()).orElseThrow();
            out.setLockedAt(java.time.LocalDateTime.now().minusMinutes(10));
            outboxRepo.save(out);
        });

        com.vyro.app.entity.OutboxReservaStock c2 = outboxTxService.reclamar(ctx.outboxId(), "worker-B");
        assertThat(c2).as("worker B debe recuperar lease vencido").isNotNull();
        assertThat(c2.getClaimToken()).isNotEqualTo(tokenA);

        boolean viejoProceso = outboxTxService.marcarProcesado(ctx.outboxId(), tokenA);
        assertThat(viejoProceso).as("worker antiguo no debe marcar PROCESADO").isFalse();

        com.vyro.app.entity.OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(enBd.getClaimToken()).isEqualTo(c2.getClaimToken());

        boolean nuevoProceso = outboxTxService.marcarProcesado(ctx.outboxId(), c2.getClaimToken());
        assertThat(nuevoProceso).isTrue();
        com.vyro.app.entity.OutboxReservaStock finalOut = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(finalOut.getEstado()).isEqualTo("PROCESADO");
        assertThat(finalOut.getClaimToken()).isNull();
    }

    @Test
    @DisplayName("Outbox: maximo de reintentos aplica backoff y se agota")
    void outboxMaximoReintentos() throws Exception {
        Usuario usuario = crearUsuario("retry1");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            Modelo m = new Modelo(); m.setCodigo("MOD-RT1"); m.setNombre("Modelo RT1"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("63"); t.setOrden(63); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("RT-A"); co.setCodigoHex("#636363"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-RT1"); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("retry test"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now()); out.setUpdatedAt(java.time.LocalDateTime.now()); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
            out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox());
        });

        for (int i = 1; i <= 5; i++) {
            com.vyro.app.entity.OutboxReservaStock claimed = outboxTxService.reclamar(ctx.outboxId(), "worker-retry");
            assertThat(claimed).as("debe reclamar intento " + i).isNotNull();
            assertThat(claimed.getIntentos()).isEqualTo(i);
            boolean failed = outboxTxService.marcarFallido(ctx.outboxId(), claimed.getClaimToken(), "fallo controlado " + i);
            assertThat(failed).isTrue();
            com.vyro.app.entity.OutboxReservaStock after = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
            assertThat(after.getEstado()).isEqualTo("FALLIDO");
            assertThat(after.getIntentos()).isEqualTo(i);
            assertThat(after.getUltimoError()).contains("fallo controlado " + i);
            if (i < 5) {
                assertThat(after.getNextAttemptAt()).as("intento %d debe programar reintento", i).isNotNull();
                final long minutosEsperados = switch (i) { case 1 -> 1L; case 2 -> 2L; case 3 -> 4L; case 4 -> 8L; default -> 0L; };
                assertThat(after.getNextAttemptAt()).isAfter(java.time.LocalDateTime.now().plusMinutes(minutosEsperados).minusSeconds(30));
                tx().executeWithoutResult(s -> {
                    com.vyro.app.entity.OutboxReservaStock out = outboxRepo.findById(ctx.outboxId()).orElseThrow();
                    out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
                    outboxRepo.save(out);
                });
            }
        }

        com.vyro.app.entity.OutboxReservaStock agotado = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(agotado.getIntentos()).isEqualTo(5);
        assertThat(agotado.getNextAttemptAt()).as("intento 5 no debe reintentar automaticamente").isNull();
        com.vyro.app.entity.OutboxReservaStock sexto = outboxTxService.reclamar(ctx.outboxId(), "worker-retry");
        assertThat(sexto).as("evento agotado no debe reclamarse automaticamente").isNull();
    }

    @Test
    @DisplayName("Outbox scheduler batch recupera pendiente y procesa reservas")
    void outboxSchedulerBatchRecuperaPendiente() throws Exception {
        Usuario usuario = crearUsuario("scheduser");
        record Ctx(Integer pedidoId, Integer detalleId, Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("DNI-SCH1"); c.setNombreRazonSocial("Cliente SCH1"); c.setTelefono("1"); c.setEstado(true); c = clienteRepo.save(c);
            Modelo m = new Modelo(); m.setCodigo("MOD-SCH1"); m.setNombre("Modelo SCH1"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("64"); t.setOrden(64); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("SC-A"); co.setCodigoHex("#646464"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-SCH1"); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(3); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            Pedido p = new Pedido(); p.setCliente(c); p.setUsuario(usuario); p.setCodigo("PED-SCH1"); p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION");
            p.setSubtotal(new BigDecimal("60")); p.setTotal(new BigDecimal("60"));
            DetallePedido d = new DetallePedido(); d.setVariante(v); d.setCantidad(3); d.setPrecioOriginal(new BigDecimal("20.00000000")); d.setBasePrecio("PAR"); d.setPrecioUnitario(new BigDecimal("20.00000000")); d.setSubtotal(new BigDecimal("60.00")); p.agregarDetalle(d);
            p = pedidoRepo.save(p);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(3); mov.setStockAnterior(0); mov.setStockNuevo(3); mov.setMotivo("Ingreso scheduler"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now()); out.setUpdatedAt(java.time.LocalDateTime.now()); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
            out = outboxRepo.save(out);
            return new Ctx(p.getIdPedido(), d.getIdDetallePedido(), out.getIdOutbox());
        });

        int procesados = outboxProcessor.procesarPendientes("TEST_SCHEDULER_BATCH");
        assertThat(procesados).isGreaterThanOrEqualTo(1);

        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        int reservada = tx().execute(s -> reservaService.reservadoActivoDetalle(ctx.detalleId()));
        com.vyro.app.entity.OutboxReservaStock outbox = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(reservada).isEqualTo(3);
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("LISTO_PARA_ENTREGA");
        assertThat(outbox.getEstado()).isEqualTo("PROCESADO");
        assertThat(outbox.getProcessedAt()).isNotNull();
        assertThat(outbox.getIntentos()).isEqualTo(1);
    }

    @Test
    @DisplayName("Outbox: dos workers reclaman simultaneamente el mismo evento (solo uno gana)")
    void outboxClaimConcurrenteReal() throws Exception {
        Usuario usuario = crearUsuario("h2race");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            Modelo m = new Modelo(); m.setCodigo("MOD-H2R1"); m.setNombre("Modelo H2R1"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("83"); t.setOrden(83); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("H2R-A"); co.setCodigoHex("#838383"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-H2R1"); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("claim race h2"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now()); out.setUpdatedAt(java.time.LocalDateTime.now()); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
            out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox());
        });

        java.util.concurrent.CountDownLatch listo = new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.atomic.AtomicReference<com.vyro.app.entity.OutboxReservaStock> r1 = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<com.vyro.app.entity.OutboxReservaStock> r2 = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<Throwable> err = new java.util.concurrent.atomic.AtomicReference<>();
        pool.submit(() -> { listo.countDown(); try { start.await(5, java.util.concurrent.TimeUnit.SECONDS); r1.set(outboxTxService.reclamar(ctx.outboxId(), "worker-A")); } catch (Throwable t) { err.set(t); } });
        pool.submit(() -> { listo.countDown(); try { start.await(5, java.util.concurrent.TimeUnit.SECONDS); r2.set(outboxTxService.reclamar(ctx.outboxId(), "worker-B")); } catch (Throwable t) { err.set(t); } });
        assertThat(listo.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(15, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        if (err.get() != null) throw new AssertionError("Error en hilo de claim concurrente", err.get());

        int ganadores = (r1.get() != null ? 1 : 0) + (r2.get() != null ? 1 : 0);
        assertThat(ganadores).as("exactamente un worker debe reclamar").isEqualTo(1);
        com.vyro.app.entity.OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(enBd.getIntentos()).isEqualTo(1);
        com.vyro.app.entity.OutboxReservaStock ganador = r1.get() != null ? r1.get() : r2.get();
        assertThat(enBd.getClaimToken()).isEqualTo(ganador.getClaimToken());
    }

    @Test
    @DisplayName("Outbox: EN_PROCESO agotado con lease vencido pasa a FALLIDO terminal sin auto-reintento")
    void outboxAgotadoStalePasaATerminal() throws Exception {
        Usuario usuario = crearUsuario("h2stale1");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            Modelo m = new Modelo(); m.setCodigo("MOD-H2ST1"); m.setNombre("Modelo H2ST1"); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("84"); t.setOrden(84); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("H2ST-A"); co.setCodigoHex("#848484"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-H2ST1"); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("stale agotado h2"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_EN_PROCESO);
            out.setIntentos(5);
            out.setLockedAt(java.time.LocalDateTime.now().minusMinutes(10));
            out.setLockedBy("worker-viejo");
            out.setClaimToken("token-viejo");
            out.setUltimoError("fallo previo");
            out.setCreatedAt(java.time.LocalDateTime.now().minusMinutes(30));
            out.setUpdatedAt(java.time.LocalDateTime.now().minusMinutes(10));
            out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox());
        });

        assertThat(outboxTxService.reclamar(ctx.outboxId(), "worker-nuevo")).isNull();
        outboxProcessor.procesarPendientes("TEST_STALE_AGOTADO");
        com.vyro.app.entity.OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("FALLIDO");
        assertThat(enBd.getIntentos()).isEqualTo(5);
        assertThat(enBd.getNextAttemptAt()).isNull();
        assertThat(enBd.getClaimToken()).isNull();
        assertThat(enBd.getLockedAt()).isNull();
        assertThat(enBd.getLockedBy()).isNull();
        assertThat(enBd.getUltimoError()).isNotBlank();
        assertThat(outboxTxService.reclamar(ctx.outboxId(), "worker-nuevo-2")).isNull();
    }
}
