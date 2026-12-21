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
}
