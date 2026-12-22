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

        int reservadaP1 = tx().execute(s -> reservaService.reservadoActivoDetalle(pedidoRepo.findById(ctx.pedido1()).orElseThrow().getDetalles().get(0).getIdDetallePedido()));
        int reservadaP2 = tx().execute(s -> reservaService.reservadoActivoDetalle(pedidoRepo.findById(ctx.pedido2()).orElseThrow().getDetalles().get(0).getIdDetallePedido()));
        int stock = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow().getStockActual());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado())).count());

        assertThat(reservadaP1 + reservadaP2).isEqualTo(5);
        assertThat(reservadaP1).isIn(0, 5);
        assertThat(reservadaP2).isIn(0, 5);
        assertThat(stock).isEqualTo(5); // reservar no descuenta stock fisico
        assertThat(reservasActivas).isLessThanOrEqualTo(2); // una por pedido como maximo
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
}
