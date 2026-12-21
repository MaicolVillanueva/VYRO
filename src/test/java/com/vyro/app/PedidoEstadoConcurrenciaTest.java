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

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<String> entregar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return "TIMEOUT";
                try {
                    pedidoService.entregarPedido(pedido.getIdPedido(), "peduserCONC2");
                    return "ENTREGADO";
                } catch (Exception e) {
                    return "ERROR:" + e.getClass().getSimpleName();
                }
            };
            Callable<String> cancelar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return "TIMEOUT";
                try {
                    pedidoService.cambiarEstado(pedido.getIdPedido(), "CANCELADO");
                    return "CANCELADO";
                } catch (Exception e) {
                    return "ERROR:" + e.getClass().getSimpleName();
                }
            };
            Future<String> f1 = pool.submit(entregar);
            Future<String> f2 = pool.submit(cancelar);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            String r1 = f1.get(20, TimeUnit.SECONDS);
            String r2 = f2.get(20, TimeUnit.SECONDS);
            List<String> resultados = List.of(r1, r2);
            assertThat(resultados).containsAnyOf("ENTREGADO", "CANCELADO");
            // uno debe fallar y el otro tener éxito
            long exitos = resultados.stream().filter(r -> r.equals("ENTREGADO") || r.equals("CANCELADO")).count();
            long errores = resultados.stream().filter(r -> r.startsWith("ERROR:")).count();
            assertThat(exitos).isEqualTo(1);
            assertThat(errores).isEqualTo(1);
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
            // cancelado: no debe haberse descontado stock físico
            assertThat(inv.getStockActual()).isEqualTo(stockInicial);
            assertThat(movSalidas).isZero();
            assertThat(reservasActivas).isZero();
        }
    }
}
