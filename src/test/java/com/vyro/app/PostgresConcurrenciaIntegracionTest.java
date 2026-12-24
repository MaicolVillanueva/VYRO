package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.service.PedidoService;
import com.vyro.app.service.ProduccionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pruebas de concurrencia real contra PostgreSQL (migraciones Flyway + ddl-auto=validate).
 * Se ejecutan solo cuando SPRING_DATASOURCE_URL apunta a PostgreSQL.
 * No usan rollback de clase: cada caso crea sus propios datos con sufijo unico.
 */
@SpringBootTest
@ActiveProfiles({"test", "ci"})
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = "jdbc:postgresql.*")
class PostgresConcurrenciaIntegracionTest {

    @Autowired private PlatformTransactionManager txManager;
    @Autowired private PedidoService pedidoService;
    @Autowired private ProduccionService produccionService;
    @Autowired private com.vyro.app.service.ReservaService reservaService;
    @Autowired private com.vyro.app.service.CatalogoService catalogoService;
    @Autowired private com.vyro.app.repository.OutboxReservaStockRepository outboxRepo;
    @Autowired private com.vyro.app.service.ReservaStockOutboxProcessor outboxProcessor;
    @Autowired private com.vyro.app.service.ReservaStockOutboxTxService outboxTxService;
    @Autowired private com.vyro.app.service.ReservaPedidoRenovador reservaPedidoRenovador;

    @Autowired private RolRepository rolRepo;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private ClienteRepository clienteRepo;
    @Autowired private ModeloRepository modeloRepo;
    @Autowired private TallaRepository tallaRepo;
    @Autowired private ColorRepository colorRepo;
    @Autowired private ProductoVarianteRepository varianteRepo;
    @Autowired private InventarioProductoRepository inventarioProductoRepo;
    @Autowired private MovimientoProductoRepository movimientoProductoRepo;
    @Autowired private PedidoRepository pedidoRepo;
    @Autowired private ReservaStockProductoRepository reservaRepo;
    @Autowired private FichaTecnicaRepository fichaRepo;
    @Autowired private OrdenProduccionRepository ordenRepo;
    @Autowired private DetalleOrdenProduccionRepository detalleOpRepo;
    @Autowired private LoteProduccionRepository loteRepo;
    @Autowired private ControlCalidadRepository controlRepo;

    private TransactionTemplate tx() { return new TransactionTemplate(txManager); }
    private String suf() { return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(); }

    private Usuario crearUsuario(String pref) {
        String s = pref + suf();
        return tx().execute(status -> {
            Rol rol = rolRepo.findByNombre("ADMIN").orElseGet(() -> {
                Rol r = new Rol();
                r.setNombre("ADMIN");
                r.setDescripcion("Rol admin");
                r.setEstado(true);
                return rolRepo.save(r);
            });
            Usuario u = new Usuario();
            u.setRol(rol); u.setNombres("PG"); u.setApellidos("Conc");
            u.setNombreUsuario(s); u.setCorreo(s + "@vyro.local");
            u.setPasswordHash("x"); u.setEstado(true);
            return usuarioRepo.save(u);
        });
    }

    private record PedidoCtx(Integer pedidoId, Integer varianteId, int stockInicial, String username) {}

    private PedidoCtx crearPedidoListoParaEntrega(String pref) {
        String s = pref + suf();
        Usuario usuario = crearUsuario(pref + "U");
        Object[] arr = tx().execute(status -> {
            Cliente cliente = new Cliente();
            cliente.setTipoDocumento("DNI");
            cliente.setNumeroDocumento(s.substring(s.length()-10));
            cliente.setNombreRazonSocial("Cliente " + s);
            cliente.setTelefono("3000000");
            cliente.setEstado(true);
            cliente = clienteRepo.save(cliente);

            Modelo modelo = new Modelo();
            modelo.setCodigo("M" + s.substring(s.length()-8)); modelo.setNombre("Modelo " + s);
            modelo.setPrecioBase(new BigDecimal("20")); modelo.setBasePrecioVenta("PAR"); modelo.setEstado(true);
            modelo = modeloRepo.save(modelo);

            Talla talla = new Talla(); talla.setNombre("T" + s.substring(s.length()-8)); talla.setOrden(1); talla.setEstado(true); talla = tallaRepo.save(talla);
            Color color = new Color(); color.setNombre("C" + s.substring(s.length()-8)); color.setCodigoHex("#111111"); color.setEstado(true); color = colorRepo.save(color);

            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo); variante.setTalla(talla); variante.setColor(color);
            variante.setCodigoSku("S" + s.substring(s.length()-8)); variante.setEstado(true); variante = varianteRepo.save(variante);

            InventarioProducto inv = new InventarioProducto();
            inv.setVariante(variante); inv.setStockActual(10); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            return new Object[]{cliente.getIdCliente(), variante.getIdVariante(), 10, usuario.getNombreUsuario()};
        });
        Integer clienteId = (Integer) arr[0];
        Integer varianteId = (Integer) arr[1];
        int stockInicial = (int) arr[2];
        String username = (String) arr[3];
        pedidoService.crearPedido(clienteId, LocalDate.now().plusDays(5), "Pedido PG " + pref,
                List.of(varianteId), List.of(5), List.of(new BigDecimal("20")), List.of("PAR"), username);
        Integer pedidoId = tx().execute(status -> pedidoRepo.findByClienteIdClienteOrderByFechaPedidoDesc(clienteId).get(0).getIdPedido());
        return new PedidoCtx(pedidoId, varianteId, stockInicial, username);
    }

    private record LoteCtx(Integer lote1, Integer lote2, Integer varianteId, Integer detalleId, String username) {}

    private LoteCtx crearOrdenConDosLotes(String pref) {
        String s = pref + suf();
        Usuario usuario = crearUsuario(pref + "U");
        return tx().execute(status -> {
            Modelo modelo = new Modelo();
            modelo.setCodigo("M" + s.substring(s.length()-8)); modelo.setNombre("Modelo " + s); modelo.setPrecioBase(new BigDecimal("20"));
            modelo.setBasePrecioVenta("PAR"); modelo.setEstado(true); modelo = modeloRepo.save(modelo);
            Talla talla = new Talla(); talla.setNombre("T" + s.substring(s.length()-8)); talla.setOrden(1); talla.setEstado(true); talla = tallaRepo.save(talla);
            Color color = new Color(); color.setNombre("C" + s.substring(s.length()-8)); color.setCodigoHex("#222222"); color.setEstado(true); color = colorRepo.save(color);
            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo); variante.setTalla(talla); variante.setColor(color);
            variante.setCodigoSku("S" + s.substring(s.length()-8)); variante.setEstado(true); variante = varianteRepo.save(variante);
            InventarioProducto inv = new InventarioProducto();
            inv.setVariante(variante); inv.setStockActual(0); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            FichaTecnica ficha = new FichaTecnica();
            ficha.setModelo(modelo); ficha.setVersion(1); ficha.setObservacion("PG " + s); ficha.setEstado(true);
            ficha.setCostoManoObraPorPar(BigDecimal.ZERO); ficha.setOtrosGastosPorPar(BigDecimal.ZERO);
            ficha = fichaRepo.save(ficha);
            OrdenProduccion op = new OrdenProduccion();
            op.setCodigo("O" + s.substring(s.length()-8)); op.setUsuario(usuario); op.setEstado("EN_PRODUCCION"); op = ordenRepo.save(op);
            DetalleOrdenProduccion det = new DetalleOrdenProduccion();
            det.setOrdenProduccion(op); det.setVariante(variante); det.setFicha(ficha);
            det.setCantidadSolicitada(12); det.setCantidadProducida(0); det.setCantidadPendiente(12);
            det.setEstado("EN_PRODUCCION"); det = detalleOpRepo.save(det);
            LoteProduccion lote1 = new LoteProduccion();
            lote1.setDetalleOp(det); lote1.setCodigo("L" + s.substring(s.length()-7) + "A"); lote1.setCantidadProgramada(6);
            lote1.setCantidadIniciada(6); lote1.setCantidadTerminada(0); lote1.setEstado("CONTROL_CALIDAD");
            lote1.setFechaInicio(LocalDateTime.now()); lote1.setCostoManoObraPorPar(BigDecimal.ZERO); lote1.setOtrosGastosPorPar(BigDecimal.ZERO);
            lote1 = loteRepo.save(lote1);
            LoteProduccion lote2 = new LoteProduccion();
            lote2.setDetalleOp(det); lote2.setCodigo("L" + s.substring(s.length()-7) + "B"); lote2.setCantidadProgramada(6);
            lote2.setCantidadIniciada(6); lote2.setCantidadTerminada(0); lote2.setEstado("CONTROL_CALIDAD");
            lote2.setFechaInicio(LocalDateTime.now()); lote2.setCostoManoObraPorPar(BigDecimal.ZERO); lote2.setOtrosGastosPorPar(BigDecimal.ZERO);
            lote2 = loteRepo.save(lote2);
            return new LoteCtx(lote1.getIdLote(), lote2.getIdLote(), variante.getIdVariante(), det.getIdDetalleOp(), usuario.getNombreUsuario());
        });
    }

    @Test
    @DisplayName("PG: dos entregas simultaneas del mismo pedido no descuentan inventario dos veces")
    void pgDosEntregasSimultaneas() throws Exception {
        PedidoCtx ctx = crearPedidoListoParaEntrega("PGE1");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> tarea = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { pedidoService.entregarPedido(ctx.pedidoId(), ctx.username()); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(tarea);
            Future<Exception> f2 = pool.submit(tarea);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception e1 = f1.get(30, TimeUnit.SECONDS);
            Exception e2 = f2.get(30, TimeUnit.SECONDS);
            List<Exception> errores = java.util.stream.Stream.of(e1, e2).filter(java.util.Objects::nonNull).toList();
            assertThat(errores).hasSize(1);
            assertThat(errores.get(0)).isInstanceOf(IllegalArgumentException.class);
            assertThat(errores.get(0).getMessage()).contains("entregado");
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
        Pedido pedido = tx().execute(s -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento())
                        && m.getVariante() != null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                        && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        assertThat(pedido.getEstado()).isEqualTo("ENTREGADO");
        assertThat(inv.getStockActual()).isEqualTo(ctx.stockInicial() - 5);
        assertThat(salidas).isEqualTo(1);
        assertThat(reservasActivas).isZero();
    }

    @Test
    @DisplayName("PG: cancelacion y entrega simultaneas son excluyentes y dejan estado consistente")
    void pgCancelacionYEntregaSimultaneas() throws Exception {
        PedidoCtx ctx = crearPedidoListoParaEntrega("PGE2");
        record Resultado(String accion, Exception error) {}
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Resultado> entregar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new Resultado("TIMEOUT", new IllegalStateException("timeout entrega"));
                try { pedidoService.entregarPedido(ctx.pedidoId(), ctx.username()); return new Resultado("ENTREGADO", null); }
                catch (Exception e) { return new Resultado("ENTREGAR_ERROR", e); }
            };
            Callable<Resultado> cancelar = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new Resultado("TIMEOUT", new IllegalStateException("timeout cancelacion"));
                try { pedidoService.cambiarEstado(ctx.pedidoId(), "CANCELADO"); return new Resultado("CANCELADO", null); }
                catch (Exception e) { return new Resultado("CANCELAR_ERROR", e); }
            };
            Future<Resultado> f1 = pool.submit(entregar);
            Future<Resultado> f2 = pool.submit(cancelar);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Resultado rEntrega = f1.get(30, TimeUnit.SECONDS);
            Resultado rCancel = f2.get(30, TimeUnit.SECONDS);
            assertThat(rEntrega.accion()).isNotEqualTo("TIMEOUT");
            assertThat(rCancel.accion()).isNotEqualTo("TIMEOUT");
            assertThat(List.of(rEntrega, rCancel)).allSatisfy(r -> {
                if (r.error() != null) {
                    assertThat(r.error()).as("Error inesperado en " + r.accion() + ": " + r.error()).isInstanceOf(IllegalArgumentException.class);
                    assertThat(r.error().getMessage()).isNotBlank();
                }
            });
            boolean entregaOk = "ENTREGADO".equals(rEntrega.accion());
            boolean cancelOk = "CANCELADO".equals(rCancel.accion());
            assertThat(entregaOk ^ cancelOk).as("Debe haber exactamente un resultado exitoso").isTrue();
            if (entregaOk) { assertThat(rCancel.error().getMessage()).contains("entregado"); }
            else { assertThat(rEntrega.error().getMessage()).contains("cancelado"); }
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
        Pedido pedido = tx().execute(s -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento())
                        && m.getVariante() != null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                        && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        assertThat(pedido.getEstado()).isIn("ENTREGADO", "CANCELADO");
        assertThat(reservasActivas).isZero();
        if ("ENTREGADO".equals(pedido.getEstado())) {
            assertThat(inv.getStockActual()).isEqualTo(ctx.stockInicial() - 5);
            assertThat(salidas).isEqualTo(1);
        } else {
            assertThat(inv.getStockActual()).isEqualTo(ctx.stockInicial());
            assertThat(salidas).isZero();
        }
    }

    @Test
    @DisplayName("PG: dos controles de calidad del mismo lote no duplican produccion")
    void pgDosControlesMismoLote() throws Exception {
        LoteCtx ctx = crearOrdenConDosLotes("PGQ1");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> tarea = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { produccionService.registrarControlCalidad(ctx.lote1(), 6, 0, 0, null, "pg mismo lote", ctx.username()); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(tarea);
            Future<Exception> f2 = pool.submit(tarea);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception e1 = f1.get(30, TimeUnit.SECONDS);
            Exception e2 = f2.get(30, TimeUnit.SECONDS);
            List<Exception> errores = java.util.stream.Stream.of(e1, e2).filter(java.util.Objects::nonNull).toList();
            assertThat(errores).hasSize(1);
            assertThat(errores.get(0)).isInstanceOf(IllegalArgumentException.class);
            assertThat(errores.get(0).getMessage()).containsIgnoringCase("control de calidad");
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
        LoteProduccion lote1 = tx().execute(s -> loteRepo.findById(ctx.lote1()).orElseThrow());
        DetalleOrdenProduccion det = tx().execute(s -> detalleOpRepo.findById(ctx.detalleId()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long controles = tx().execute(s -> controlRepo.findAll().stream()
                .filter(c -> c.getLote() != null && ctx.lote1().equals(c.getLote().getIdLote())).count());
        assertThat(lote1.getEstado()).isEqualTo("TERMINADO");
        assertThat(controles).isEqualTo(1);
        assertThat(det.getCantidadProducida()).isEqualTo(6);
        assertThat(det.getCantidadProducida()).isLessThanOrEqualTo(det.getCantidadSolicitada());
        assertThat(inv.getStockActual()).isEqualTo(6);
    }

    @Test
    @DisplayName("PG: dos lotes distintos de la misma orden se cierran en concurrencia sin perder produccion")
    void pgDosLotesDistintosMismaOrdenConcurrentes() throws Exception {
        LoteCtx ctx = crearOrdenConDosLotes("PGQ2");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> t1 = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { produccionService.registrarControlCalidad(ctx.lote1(), 6, 0, 0, null, "pg lote1", ctx.username()); return null; }
                catch (Exception e) { return e; }
            };
            Callable<Exception> t2 = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { produccionService.registrarControlCalidad(ctx.lote2(), 6, 0, 0, null, "pg lote2", ctx.username()); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(t1);
            Future<Exception> f2 = pool.submit(t2);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception e1 = f1.get(30, TimeUnit.SECONDS);
            Exception e2 = f2.get(30, TimeUnit.SECONDS);
            List<Exception> errores = java.util.stream.Stream.of(e1, e2).filter(java.util.Objects::nonNull).toList();
            assertThat(errores).as("Ambos lotes legitimos deben completarse en PG: " + errores).isEmpty();
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
        DetalleOrdenProduccion det = tx().execute(s -> detalleOpRepo.findById(ctx.detalleId()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        LoteProduccion lote1 = tx().execute(s -> loteRepo.findById(ctx.lote1()).orElseThrow());
        LoteProduccion lote2 = tx().execute(s -> loteRepo.findById(ctx.lote2()).orElseThrow());
        long controles = tx().execute(s -> controlRepo.findAll().stream()
                .filter(c -> c.getLote() != null && (ctx.lote1().equals(c.getLote().getIdLote()) || ctx.lote2().equals(c.getLote().getIdLote()))).count());
        long movs = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "ENTRADA_PRODUCCION".equals(m.getTipoMovimiento()) && m.getVariante() != null
                        && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        assertThat(lote1.getEstado()).isEqualTo("TERMINADO");
        assertThat(lote2.getEstado()).isEqualTo("TERMINADO");
        assertThat(controles).isEqualTo(2);
        assertThat(movs).isEqualTo(2);
        assertThat(det.getCantidadProducida()).isEqualTo(12);
        assertThat(det.getCantidadPendiente()).isEqualTo(0);
        assertThat(det.getCantidadProducida()).isLessThanOrEqualTo(det.getCantidadSolicitada());
        assertThat(inv.getStockActual()).isEqualTo(12);
    }

    @Test
    @DisplayName("PG: dos cancelaciones simultaneas del mismo pedido solo aplican una vez")
    void pgDosCancelacionesSimultaneas() throws Exception {
        PedidoCtx ctx = crearPedidoListoParaEntrega("PGC1");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> tarea = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { pedidoService.cambiarEstado(ctx.pedidoId(), "CANCELADO"); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(tarea);
            Future<Exception> f2 = pool.submit(tarea);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception e1 = f1.get(30, TimeUnit.SECONDS);
            Exception e2 = f2.get(30, TimeUnit.SECONDS);
            List<Exception> errores = java.util.stream.Stream.of(e1, e2).filter(java.util.Objects::nonNull).toList();
            assertThat(errores).hasSize(1);
            assertThat(errores.get(0)).isInstanceOf(IllegalArgumentException.class);
            assertThat(errores.get(0).getMessage()).containsIgnoringCase("cancelado");
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
        Pedido pedido = tx().execute(s -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(s -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long reservasActivas = tx().execute(s -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                        && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(s -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento())
                        && m.getVariante() != null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        assertThat(pedido.getEstado()).isEqualTo("CANCELADO");
        assertThat(inv.getStockActual()).isEqualTo(ctx.stockInicial());
        assertThat(reservasActivas).isZero();
        assertThat(salidas).isZero();
    }

    @Test
    @DisplayName("PG: dos reservas simultaneas sobre mismas existencias no sobre-reservan stock")
    void pgDosReservasSimultaneasNoSobreReservan() throws Exception {
        String sfx = "RS" + suf().substring(0, 6);
        Usuario usuario = crearUsuario("RSU");
        record Ctx(Integer pedido1, Integer pedido2, Integer varianteId, int stock) {}
        Ctx ctx = tx().execute(status -> {
            Cliente c1 = new Cliente(); c1.setTipoDocumento("DNI"); c1.setNumeroDocumento("A"+sfx); c1.setNombreRazonSocial("Cli1 "+sfx); c1.setTelefono("1"); c1.setEstado(true); c1 = clienteRepo.save(c1);
            Cliente c2 = new Cliente(); c2.setTipoDocumento("DNI"); c2.setNumeroDocumento("B"+sfx); c2.setNombreRazonSocial("Cli2 "+sfx); c2.setTelefono("2"); c2.setEstado(true); c2 = clienteRepo.save(c2);
            Modelo modelo = new Modelo(); modelo.setCodigo("M"+sfx); modelo.setNombre("Modelo "+sfx); modelo.setPrecioBase(new BigDecimal("20")); modelo.setBasePrecioVenta("PAR"); modelo.setEstado(true); modelo = modeloRepo.save(modelo);
            Talla talla = new Talla(); talla.setNombre("T"+sfx.substring(0,6)); talla.setOrden(1); talla.setEstado(true); talla = tallaRepo.save(talla);
            Color color = new Color(); color.setNombre("C"+sfx.substring(0,6)); color.setCodigoHex("#333333"); color.setEstado(true); color = colorRepo.save(color);
            ProductoVariante variante = new ProductoVariante(); variante.setModelo(modelo); variante.setTalla(talla); variante.setColor(color); variante.setCodigoSku("S"+sfx); variante.setEstado(true); variante = varianteRepo.save(variante);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(variante); inv.setStockActual(5); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            Pedido p1 = new Pedido(); p1.setCliente(c1); p1.setUsuario(usuario); p1.setCodigo("P"+sfx+"1"); p1.setEstado("PENDIENTE"); p1.setSubtotal(new BigDecimal("100")); p1.setTotal(new BigDecimal("100"));
            DetallePedido d1 = new DetallePedido(); d1.setVariante(variante); d1.setCantidad(5); d1.setPrecioOriginal(new BigDecimal("20.00000000")); d1.setBasePrecio("PAR"); d1.setPrecioUnitario(new BigDecimal("20.00000000")); d1.setSubtotal(new BigDecimal("100.00")); p1.agregarDetalle(d1); p1 = pedidoRepo.save(p1);
            Pedido p2 = new Pedido(); p2.setCliente(c2); p2.setUsuario(usuario); p2.setCodigo("P"+sfx+"2"); p2.setEstado("PENDIENTE"); p2.setSubtotal(new BigDecimal("100")); p2.setTotal(new BigDecimal("100"));
            DetallePedido d2 = new DetallePedido(); d2.setVariante(variante); d2.setCantidad(5); d2.setPrecioOriginal(new BigDecimal("20.00000000")); d2.setBasePrecio("PAR"); d2.setPrecioUnitario(new BigDecimal("20.00000000")); d2.setSubtotal(new BigDecimal("100.00")); p2.agregarDetalle(d2); p2 = pedidoRepo.save(p2);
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
            Integer r1 = f1.get(30, TimeUnit.SECONDS);
            Integer r2 = f2.get(30, TimeUnit.SECONDS);
            assertThat(r1 + r2).as("Total reservado no debe superar stock").isEqualTo(5);
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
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
    @DisplayName("PG: ingreso de inventario y cancelacion simultaneos no causan deadlock ni reservas fantasma")
    void pgIngresoInventarioYCancelacionSimultaneos() throws Exception {
        PedidoCtx ctx = crearPedidoListoParaEntrega("IC" + suf().substring(0, 4));
        // dejar sin stock y sin reservas activas
        tx().executeWithoutResult(st -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow();
            inv.setStockActual(0); inventarioProductoRepo.save(inv);
            reservaRepo.findAll().stream()
                    .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                            && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido()))
                    .forEach(r -> { r.setEstado("LIBERADA"); reservaRepo.save(r); });
            Pedido p = pedidoRepo.findById(ctx.pedidoId()).orElseThrow();
            p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION"); pedidoRepo.save(p);
        });
        String usuario = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow().getUsuario().getNombreUsuario());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> ingreso = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { catalogoService.registrarMovimiento(ctx.varianteId(), "ENTRADA_AJUSTE", 5, "Ingreso PG", usuario); return null; }
                catch (Exception e) { return e; }
            };
            Callable<Exception> cancelacion = () -> {
                listo.countDown();
                if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera");
                try { pedidoService.cambiarEstado(ctx.pedidoId(), "CANCELADO"); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(ingreso);
            Future<Exception> f2 = pool.submit(cancelacion);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eIngreso = f1.get(30, TimeUnit.SECONDS);
            Exception eCancel = f2.get(30, TimeUnit.SECONDS);
            assertThat(eIngreso).as("Ingreso no debe fallar").isNull();
            if (eCancel != null) {
                assertThat(eCancel).isInstanceOf(IllegalArgumentException.class);
            }
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(st -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long reservasActivas = tx().execute(st -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(st -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante() != null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        long entradas = tx().execute(st -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "ENTRADA_AJUSTE".equals(m.getTipoMovimiento()) && m.getVariante() != null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        assertThat(entradas).isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(5);
        assertThat(salidas).isZero();
        assertThat(actualizado.getEstado()).isEqualTo("CANCELADO");
        assertThat(reservasActivas).isZero();
    }

    @Test
    @DisplayName("PG: renovacion de reservas y cancelacion simultaneas dejan pedido cancelado sin reservas")
    void pgRenovacionYCancelacionSimultaneas() throws Exception {
        PedidoCtx ctx = crearPedidoListoParaEntrega("RC" + suf().substring(0, 4));
        tx().executeWithoutResult(st -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow();
            inv.setStockActual(5); inventarioProductoRepo.save(inv);
            reservaRepo.findAll().stream()
                    .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                            && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido()))
                    .forEach(r -> { r.setEstado("LIBERADA"); reservaRepo.save(r); });
            Pedido p = pedidoRepo.findById(ctx.pedidoId()).orElseThrow();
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
                try { pedidoService.cambiarEstado(ctx.pedidoId(), "CANCELADO"); return null; }
                catch (Exception e) { return e; }
            };
            Future<Exception> f1 = pool.submit(renovar);
            Future<Exception> f2 = pool.submit(cancelar);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eRenovar = f1.get(30, TimeUnit.SECONDS);
            Exception eCancelar = f2.get(30, TimeUnit.SECONDS);
            assertThat(eRenovar).as("Renovacion no debe fallar").isNull();
            assertThat(eCancelar).as("Cancelacion no debe fallar").isNull();
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }

        Pedido actualizado = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(st -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long reservasActivas = tx().execute(st -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(st -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante() != null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        assertThat(actualizado.getEstado()).isEqualTo("CANCELADO");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("CANCELADO");
        assertThat(reservasActivas).isZero();
        assertThat(inv.getStockActual()).isEqualTo(5);
        assertThat(salidas).isZero();
    }

    @Test
    @DisplayName("PG: renovacion de reservas no revive pedido ya entregado")
    void pgRenovacionNoRevivePedidoEntregado() throws Exception {
        PedidoCtx ctx = crearPedidoListoParaEntrega("RE" + suf().substring(0, 4));
        String usuario = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow().getUsuario().getNombreUsuario());
        pedidoService.entregarPedido(ctx.pedidoId(), usuario);
        tx().executeWithoutResult(st -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow();
            inv.setStockActual(10); inventarioProductoRepo.save(inv);
        });
        reservaService.renovarReservasPendientes();

        Pedido actualizado = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        long reservasActivas = tx().execute(st -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(st -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante() != null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        InventarioProducto inv = tx().execute(st -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("ENTREGADO");
        assertThat(reservasActivas).isZero();
        assertThat(salidas).isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(10);
    }

    @Test
    @DisplayName("PG: rollback de ingreso no guarda movimiento ni dispara renovacion")
    void pgRollbackIngresoNoEjecutaRenovacion() throws Exception {
        PedidoCtx ctx = crearPedidoListoParaEntrega("RC" + suf().substring(0, 4));
        tx().executeWithoutResult(st -> {
            InventarioProducto inv = inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow();
            inv.setStockActual(0); inventarioProductoRepo.save(inv);
            reservaRepo.findAll().stream()
                    .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                            && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido()))
                    .forEach(r -> { r.setEstado("LIBERADA"); reservaRepo.save(r); });
            Pedido p = pedidoRepo.findById(ctx.pedidoId()).orElseThrow();
            p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION"); pedidoRepo.save(p);
        });
        String usuario = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow().getUsuario().getNombreUsuario());

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> tx().executeWithoutResult(st -> {
            catalogoService.registrarMovimiento(ctx.varianteId(), "ENTRADA_AJUSTE", 5, "Ingreso rollback PG", usuario);
            throw new RuntimeException("Fallo controlado antes del commit");
        }));

        Pedido actualizado = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(st -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long entradas = tx().execute(st -> movimientoProductoRepo.findAll().stream()
                .filter(m -> "ENTRADA_AJUSTE".equals(m.getTipoMovimiento()) && m.getVariante() != null && ctx.varianteId().equals(m.getVariante().getIdVariante())
                        && "Ingreso rollback PG".equals(m.getMotivo())).count());
        long reservasActivas = tx().execute(st -> reservaRepo.findAll().stream()
                .filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido() != null
                        && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());

        assertThat(inv.getStockActual()).isEqualTo(0);
        assertThat(entradas).isZero();
        assertThat(reservasActivas).isZero();
        assertThat(actualizado.getEstado()).isEqualTo("PENDIENTE");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("PENDIENTE_PRODUCCION");
    }

    @Test
    @DisplayName("PG Escenario A: ingreso 5 y entrega simultanea de pedido de 10 (5 reservados)")
    void pgIngresoYEntregaSimultaneosPedidoParcialmenteReservado() throws Exception {
        String sfx = "EA" + suf().substring(0, 5);
        Usuario usuario = crearUsuario("EAU");
        record Ctx(Integer pedidoId, Integer varianteId) {}
        Ctx ctx = tx().execute(st -> {
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("D"+sfx); c.setNombreRazonSocial("Cli "+sfx); c.setTelefono("1"); c.setEstado(true); c = clienteRepo.save(c);
            Modelo m = new Modelo(); m.setCodigo("M"+sfx); m.setNombre("Mod "+sfx); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("T"+sfx.substring(0,4)); t.setOrden(99); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("C"+sfx.substring(0,4)); co.setCodigoHex("#445566"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("S"+sfx); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(5); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            Pedido p = new Pedido(); p.setCliente(c); p.setUsuario(usuario); p.setCodigo("P"+sfx); p.setEstado("CONFIRMADO"); p.setEstadoAtencion("RESERVA_PARCIAL");
            p.setSubtotal(new BigDecimal("200")); p.setTotal(new BigDecimal("200"));
            DetallePedido d = new DetallePedido(); d.setVariante(v); d.setCantidad(10); d.setPrecioOriginal(new BigDecimal("20.00000000")); d.setBasePrecio("PAR"); d.setPrecioUnitario(new BigDecimal("20.00000000")); d.setSubtotal(new BigDecimal("200.00")); p.agregarDetalle(d); p = pedidoRepo.save(p);
            ReservaStockProducto r = new ReservaStockProducto(); r.setDetallePedido(d); r.setVariante(v); r.setCantidad(5); r.setEstado(ReservaStockProducto.ESTADO_ACTIVA); reservaRepo.save(r);
            return new Ctx(p.getIdPedido(), v.getIdVariante());
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> ingreso = () -> { listo.countDown(); if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera"); try { catalogoService.registrarMovimiento(ctx.varianteId(), "ENTRADA_AJUSTE", 5, "Ingreso parcial PG", usuario.getNombreUsuario()); return null; } catch (Exception e) { return e; } };
            Callable<Exception> entrega = () -> { listo.countDown(); if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera"); try { pedidoService.entregarPedido(ctx.pedidoId(), usuario.getNombreUsuario()); return null; } catch (Exception e) { return e; } };
            Future<Exception> f1 = pool.submit(ingreso); Future<Exception> f2 = pool.submit(entrega);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eIngreso = f1.get(30, TimeUnit.SECONDS);
            Exception eEntrega = f2.get(30, TimeUnit.SECONDS);
            assertThat(eIngreso).isNull();
            if (eEntrega != null) {
                assertThat(eEntrega).isInstanceOf(IllegalArgumentException.class);
                // Renovacion automatica por AFTER_COMMIT/outbox ya debio correr; solo se reintenta entrega.
                pedidoService.entregarPedido(ctx.pedidoId(), usuario.getNombreUsuario());
            }
        } finally { pool.shutdown(); assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue(); }

        Pedido actualizado = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(st -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long reservasActivas = tx().execute(st -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido()!=null && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long reservasConsumidas = tx().execute(st -> reservaRepo.findAll().stream().filter(r -> "CONSUMIDA".equals(r.getEstado()) && r.getDetallePedido()!=null && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long entradas = tx().execute(st -> movimientoProductoRepo.findAll().stream().filter(m -> "ENTRADA_AJUSTE".equals(m.getTipoMovimiento()) && m.getVariante()!=null && ctx.varianteId().equals(m.getVariante().getIdVariante()) && "Ingreso parcial PG".equals(m.getMotivo())).count());
        long salidas = tx().execute(st -> movimientoProductoRepo.findAll().stream().filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante()!=null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(entradas).isEqualTo(1);
        assertThat(salidas).isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(0);
        assertThat(reservasActivas).isZero();
        assertThat(reservasConsumidas).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("PG Escenario C: renovacion y entrega simultaneas no reviven reservas")
    void pgRenovacionYEntregaSimultaneas() throws Exception {
        PedidoCtx ctx = crearPedidoListoParaEntrega("ER" + suf().substring(0, 4));
        String usuario = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow().getUsuario().getNombreUsuario());
        int stockInicial = ctx.stockInicial();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Callable<Exception> renovar = () -> { listo.countDown(); if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera"); try { reservaService.renovarReservasPendientes(); return null; } catch (Exception e) { return e; } };
            Callable<Exception> entregar = () -> { listo.countDown(); if (!inicio.await(5, TimeUnit.SECONDS)) return new IllegalStateException("timeout barrera"); try { pedidoService.entregarPedido(ctx.pedidoId(), usuario); return null; } catch (Exception e) { return e; } };
            Future<Exception> f1 = pool.submit(renovar); Future<Exception> f2 = pool.submit(entregar);
            assertThat(listo.await(5, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            Exception eRenovar = f1.get(30, TimeUnit.SECONDS);
            Exception eEntregar = f2.get(30, TimeUnit.SECONDS);
            assertThat(eRenovar).isNull();
            if (eEntregar != null) {
                assertThat(eEntregar).isInstanceOf(IllegalArgumentException.class);
                assertThat(eEntregar.getMessage()).containsIgnoringCase("entregado");
            }
        } finally { pool.shutdown(); assertThat(pool.awaitTermination(15, TimeUnit.SECONDS)).isTrue(); }
        Pedido actualizado = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        InventarioProducto inv = tx().execute(st -> inventarioProductoRepo.findByVarianteIdVariante(ctx.varianteId()).orElseThrow());
        long reservasActivas = tx().execute(st -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido()!=null && ctx.pedidoId().equals(r.getDetallePedido().getPedido().getIdPedido())).count());
        long salidas = tx().execute(st -> movimientoProductoRepo.findAll().stream().filter(m -> "SALIDA_ENTREGA_PEDIDO".equals(m.getTipoMovimiento()) && m.getVariante()!=null && ctx.varianteId().equals(m.getVariante().getIdVariante())).count());
        assertThat(actualizado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(reservasActivas).isZero();
        assertThat(salidas).isEqualTo(1);
        assertThat(inv.getStockActual()).isEqualTo(stockInicial - 5);
    }

    @Test
    @DisplayName("PG: outbox recovery procesa evento pendiente e idempotente al reprocesar")
    void pgOutboxRecoveryEIdempotencia() throws Exception {
        Usuario usuario = crearUsuario("RC");
        record Ctx(Integer pedidoId, Integer varianteId, Integer detalleId, Long movimientoId) {}
        Ctx ctx = tx().execute(st -> {
            String sfx = "RC" + suf().substring(0, 5);
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("D"+sfx); c.setNombreRazonSocial("Cli "+sfx); c.setTelefono("1"); c.setEstado(true); c = clienteRepo.save(c);
            Modelo m = new Modelo(); m.setCodigo("M"+sfx); m.setNombre("Mod "+sfx); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("T"+sfx.substring(0,4)); t.setOrden(98); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("C"+sfx.substring(0,4)); co.setCodigoHex("#667788"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("S"+sfx); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(5); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            Pedido p = new Pedido(); p.setCliente(c); p.setUsuario(usuario); p.setCodigo("P"+sfx); p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION");
            p.setSubtotal(new BigDecimal("100")); p.setTotal(new BigDecimal("100"));
            DetallePedido d = new DetallePedido(); d.setVariante(v); d.setCantidad(5); d.setPrecioOriginal(new BigDecimal("20.00000000")); d.setBasePrecio("PAR"); d.setPrecioUnitario(new BigDecimal("20.00000000")); d.setSubtotal(new BigDecimal("100.00")); p.agregarDetalle(d); p = pedidoRepo.save(p);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(5); mov.setStockAnterior(0); mov.setStockNuevo(5); mov.setMotivo("Ingreso recovery PG"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now());
            outboxRepo.save(out);
            return new Ctx(p.getIdPedido(), v.getIdVariante(), d.getIdDetallePedido(), mov.getIdMovimientoProducto());
        });

        Long outboxId = tx().execute(st -> outboxRepo.findByIdMovimientoProducto(ctx.movimientoId()).orElseThrow().getIdOutbox());
        outboxProcessor.procesarOutbox(outboxId, "TEST_RECOVERY_PG");

        Pedido actualizado = tx().execute(st -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        int reservada = tx().execute(st -> reservaService.reservadoActivoDetalle(ctx.detalleId()));
        com.vyro.app.entity.OutboxReservaStock outbox = tx().execute(st -> outboxRepo.findById(outboxId).orElseThrow());
        long entradas = tx().execute(st -> movimientoProductoRepo.findAll().stream().filter(m -> m.getIdMovimientoProducto() != null && m.getIdMovimientoProducto().equals(ctx.movimientoId())).count());
        assertThat(entradas).isEqualTo(1);
        assertThat(reservada).isEqualTo(5);
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("LISTO_PARA_ENTREGA");
        assertThat(outbox.getEstado()).isEqualTo("PROCESADO");

        outboxProcessor.procesarOutbox(outboxId, "TEST_DUPLICADO_PG");
        int reservada2 = tx().execute(st -> reservaService.reservadoActivoDetalle(ctx.detalleId()));
        long reservasActivas = tx().execute(st -> reservaRepo.findAll().stream().filter(r -> "ACTIVA".equals(r.getEstado()) && r.getDetallePedido()!=null && ctx.detalleId().equals(r.getDetallePedido().getIdDetallePedido())).count());
        assertThat(reservada2).isEqualTo(5);
        assertThat(reservasActivas).isEqualTo(1);
    }

    @Test
    @DisplayName("PG Outbox claim: solo un worker reclama el mismo evento")
    void outboxSoloUnWorkerReclama() throws Exception {
        Usuario usuario = crearUsuario("pgclaim1c");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            String u = suf();
            Modelo m = new Modelo(); m.setCodigo("MOD-PGCL1-"+u); m.setNombre("Modelo PGCL1 "+u); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("T"+u.substring(0,8)); t.setOrden(191); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("PGCL-A-"+u); co.setCodigoHex("#919191"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-PGCL1-"+u); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("claim pg"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now()); out.setUpdatedAt(java.time.LocalDateTime.now()); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
            out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox());
        });

        com.vyro.app.entity.OutboxReservaStock c1 = outboxTxService.reclamar(ctx.outboxId(), "worker-A");
        com.vyro.app.entity.OutboxReservaStock c2 = outboxTxService.reclamar(ctx.outboxId(), "worker-C");

        assertThat(c1).isNotNull();
        assertThat(c1.getClaimToken()).isNotBlank();
        assertThat(c2).as("segundo worker no debe reclamar evento ya EN_PROCESO").isNull();
        com.vyro.app.entity.OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(enBd.getClaimToken()).isEqualTo(c1.getClaimToken());
        assertThat(enBd.getIntentos()).isEqualTo(1);
    }

    @Test
    @DisplayName("PG Outbox: worker antiguo pierde propiedad tras reclamo vencido")
    void outboxWorkerAntiguoPierdePropiedad() throws Exception {
        Usuario usuario = crearUsuario("pgclaim2c");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            String u = suf();
            Modelo m = new Modelo(); m.setCodigo("MOD-PGCL2-"+u); m.setNombre("Modelo PGCL2 "+u); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("T"+u.substring(0,8)); t.setOrden(192); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("PGCL-B-"+u); co.setCodigoHex("#929292"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-PGCL2-"+u); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("claim stale pg"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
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

        com.vyro.app.entity.OutboxReservaStock c2 = outboxTxService.reclamar(ctx.outboxId(), "worker-C");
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
    }

    @Test
    @DisplayName("PG Outbox: maximo de reintentos aplica backoff y se agota")
    void outboxMaximoReintentos() throws Exception {
        Usuario usuario = crearUsuario("pgretry1c");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            String u = suf();
            Modelo m = new Modelo(); m.setCodigo("MOD-PGRT1-"+u); m.setNombre("Modelo PGRT1 "+u); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("T"+u.substring(0,8)); t.setOrden(193); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("PGRT-A-"+u); co.setCodigoHex("#939393"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-PGRT1-"+u); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("retry pg"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now()); out.setUpdatedAt(java.time.LocalDateTime.now()); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
            out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox());
        });

        for (int i = 1; i <= 5; i++) {
            com.vyro.app.entity.OutboxReservaStock claimed = outboxTxService.reclamar(ctx.outboxId(), "worker-retry");
            assertThat(claimed).as("debe reclamar intento " + i).isNotNull();
            boolean failed = outboxTxService.marcarFallido(ctx.outboxId(), claimed.getClaimToken(), "fallo controlado " + i);
            assertThat(failed).isTrue();
            com.vyro.app.entity.OutboxReservaStock after = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
            if (i < 5) {
                assertThat(after.getNextAttemptAt()).as("intento %d debe programar reintento", i).isNotNull();
                tx().executeWithoutResult(s -> { com.vyro.app.entity.OutboxReservaStock out = outboxRepo.findById(ctx.outboxId()).orElseThrow(); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1)); outboxRepo.save(out); });
            }
        }
        com.vyro.app.entity.OutboxReservaStock agotado = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(agotado.getIntentos()).isEqualTo(5);
        assertThat(agotado.getNextAttemptAt()).isNull();
        assertThat(outboxTxService.reclamar(ctx.outboxId(), "worker-retry")).isNull();
    }

    @Test
    @DisplayName("PG Outbox scheduler batch recupera pendiente y procesa reservas")
    void outboxSchedulerBatchRecuperaPendiente() throws Exception {
        Usuario usuario = crearUsuario("pgsched1c");
        record Ctx(Integer pedidoId, Integer detalleId, Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            String u = suf();
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("DNI-PGSCH1-"+u); c.setNombreRazonSocial("Cliente PGSCH1"); c.setTelefono("1"); c.setEstado(true); c = clienteRepo.save(c);
            Modelo m = new Modelo(); m.setCodigo("MOD-PGSCH1-"+u); m.setNombre("Modelo PGSCH1 "+u); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("T"+u.substring(0,8)); t.setOrden(194); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("PGSC-A-"+u); co.setCodigoHex("#949494"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-PGSCH1-"+u); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(3); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            Pedido p = new Pedido(); p.setCliente(c); p.setUsuario(usuario); p.setCodigo("PED-PGSCH1-"+u); p.setEstado("PENDIENTE"); p.setEstadoAtencion("PENDIENTE_PRODUCCION");
            p.setSubtotal(new BigDecimal("60")); p.setTotal(new BigDecimal("60"));
            DetallePedido d = new DetallePedido(); d.setVariante(v); d.setCantidad(3); d.setPrecioOriginal(new BigDecimal("20.00000000")); d.setBasePrecio("PAR"); d.setPrecioUnitario(new BigDecimal("20.00000000")); d.setSubtotal(new BigDecimal("60.00")); p.agregarDetalle(d);
            p = pedidoRepo.save(p);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(3); mov.setStockAnterior(0); mov.setStockNuevo(3); mov.setMotivo("Ingreso scheduler pg"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            com.vyro.app.entity.OutboxReservaStock out = new com.vyro.app.entity.OutboxReservaStock();
            out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(com.vyro.app.entity.OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(java.time.LocalDateTime.now()); out.setUpdatedAt(java.time.LocalDateTime.now()); out.setNextAttemptAt(java.time.LocalDateTime.now().minusSeconds(1));
            out = outboxRepo.save(out);
            return new Ctx(p.getIdPedido(), d.getIdDetallePedido(), out.getIdOutbox());
        });

        int procesados = outboxProcessor.procesarPendientes("TEST_SCHEDULER_BATCH_PG");
        assertThat(procesados).isGreaterThanOrEqualTo(1);
        Pedido actualizado = tx().execute(s -> pedidoRepo.findById(ctx.pedidoId()).orElseThrow());
        int reservada = tx().execute(s -> reservaService.reservadoActivoDetalle(ctx.detalleId()));
        com.vyro.app.entity.OutboxReservaStock outbox = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(reservada).isEqualTo(3);
        assertThat(actualizado.getEstadoAtencion()).isEqualTo("LISTO_PARA_ENTREGA");
        assertThat(outbox.getEstado()).isEqualTo("PROCESADO");
    }

    @Test
    @DisplayName("PG Outbox: dos workers reclaman simultaneamente el mismo evento (solo uno gana)")
    void outboxClaimConcurrenteReal() throws Exception {
        Usuario usuario = crearUsuario("pgclaimracec");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            String u = suf();
            Modelo m = new Modelo(); m.setCodigo("MOD-PGRACE1-"+u); m.setNombre("Modelo PGRACE1 "+u); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("T"+u.substring(0,8)); t.setOrden(195); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("PGRACE-A-"+u); co.setCodigoHex("#959595"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-PGRACE1-"+u); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("claim race pg"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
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

        pool.submit(() -> {
            listo.countDown();
            try {
                start.await(5, java.util.concurrent.TimeUnit.SECONDS);
                r1.set(outboxTxService.reclamar(ctx.outboxId(), "worker-A"));
            } catch (Throwable t) { err.set(t); }
        });
        pool.submit(() -> {
            listo.countDown();
            try {
                start.await(5, java.util.concurrent.TimeUnit.SECONDS);
                r2.set(outboxTxService.reclamar(ctx.outboxId(), "worker-C"));
            } catch (Throwable t) { err.set(t); }
        });

        assertThat(listo.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(15, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        if (err.get() != null) throw new AssertionError("Error en hilo de claim concurrente", err.get());

        int ganadores = (r1.get() != null ? 1 : 0) + (r2.get() != null ? 1 : 0);
        assertThat(ganadores).as("exactamente un worker debe reclamar").isEqualTo(1);

        com.vyro.app.entity.OutboxReservaStock ganador = r1.get() != null ? r1.get() : r2.get();
        assertThat(ganador.getClaimToken()).isNotBlank();
        com.vyro.app.entity.OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(enBd.getIntentos()).isEqualTo(1);
        assertThat(enBd.getClaimToken()).isEqualTo(ganador.getClaimToken());
    }

    @Test
    @DisplayName("PG Outbox: EN_PROCESO agotado con lease vencido pasa a FALLIDO terminal sin auto-reintento")
    void outboxAgotadoStalePasaATerminal() throws Exception {
        Usuario usuario = crearUsuario("pgstale1c");
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(s -> {
            String u = suf();
            Modelo m = new Modelo(); m.setCodigo("MOD-PGST1-"+u); m.setNombre("Modelo PGST1 "+u); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("T"+u.substring(0,8)); t.setOrden(196); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("PGST-A-"+u); co.setCodigoHex("#969696"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-PGST1-"+u); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(1); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(1); mov.setStockAnterior(0); mov.setStockNuevo(1); mov.setMotivo("stale agotado"); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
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

        // No debe ser reclamable automaticamente
        assertThat(outboxTxService.reclamar(ctx.outboxId(), "worker-nuevo")).isNull();

        // La recuperacion por lote debe marcarlo terminal (sin auto-reintento)
        outboxProcessor.procesarPendientes("TEST_STALE_AGOTADO");

        com.vyro.app.entity.OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("FALLIDO");
        assertThat(enBd.getIntentos()).isEqualTo(5);
        assertThat(enBd.getNextAttemptAt()).isNull();
        assertThat(enBd.getClaimToken()).isNull();
        assertThat(enBd.getLockedAt()).isNull();
        assertThat(enBd.getLockedBy()).isNull();
        assertThat(enBd.getUltimoError()).isNotBlank();

        // Sigue sin ser reclamable
        assertThat(outboxTxService.reclamar(ctx.outboxId(), "worker-nuevo-2")).isNull();
    }

    @Test
    void outboxLockTransaccionalImpideReclamoMientrasReservaActiva() throws Exception {
        Usuario usuario = crearUsuario("pglocka"+suf().substring(0,6));
        record Ctx(Long outboxId) {}
        Ctx ctx = tx().execute(status -> {
            String u = java.util.UUID.randomUUID().toString().replace("-","").substring(0,10);
            Modelo m = new Modelo(); m.setCodigo("MOD-PGLA-"+u); m.setNombre("Modelo PGLOCKA "+u); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); t.setNombre("L"+u.substring(0,8)); t.setOrden(197); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("PGLOCK-A-"+u); co.setCodigoHex("#A1A1A1"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-PGLA-"+u); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(10); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(10); mov.setStockAnterior(0); mov.setStockNuevo(10); mov.setMotivo("lock pg "+suf().substring(0,4)); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            OutboxReservaStock out = new OutboxReservaStock(); out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE"); out.setEstado(OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(LocalDateTime.now()); out.setUpdatedAt(LocalDateTime.now()); out.setNextAttemptAt(LocalDateTime.now()); out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox());
        });

        OutboxReservaStock claimedA = outboxTxService.reclamar(ctx.outboxId(), "worker-A");
        assertThat(claimedA).isNotNull();
        String tokenA = claimedA.getClaimToken();

        // Hacer que el lease parezca vencido en BD (reclamable por regla de stale),
        // pero A tomara lock transaccional antes de que B pueda reclamar.
        tx().execute(status -> {
            OutboxReservaStock out = outboxRepo.findById(ctx.outboxId()).orElseThrow();
            out.setLockedAt(LocalDateTime.now().minusMinutes(10));
            outboxRepo.saveAndFlush(out);
            return null;
        });

        java.util.concurrent.CountDownLatch lockAdquirido = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch liberar = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.atomic.AtomicReference<Throwable> errorA = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicBoolean aTermino = new java.util.concurrent.atomic.AtomicBoolean(false);

        // Worker A: adquiere lock transaccional FOR UPDATE (simula tx de reserva en curso)
        // y refresca lease en la entidad; NO commitea hasta que se libere el latch.
        java.util.concurrent.Future<?> fa = pool.submit(() -> {
            try {
                new TransactionTemplate(txManager).execute(status -> {
                    outboxTxService.asegurarPropiedadParaReserva(ctx.outboxId(), tokenA);
                    lockAdquirido.countDown();
                    try { liberar.await(10, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); }
                    return null;
                });
                aTermino.set(true);
            } catch (Throwable t) { errorA.set(t); lockAdquirido.countDown(); }
        });

        assertThat(lockAdquirido.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        assertThat(errorA.get()).isNull();

        // Worker B: intenta reclamar mientras A mantiene lock. El UPDATE deberia bloquear en PG.
        java.util.concurrent.Future<OutboxReservaStock> fb = pool.submit(() -> outboxTxService.reclamar(ctx.outboxId(), "worker-B"));

        // Mientras A sigue activo, B no debe haber reclamado (bloqueado por FOR UPDATE).
        java.util.concurrent.TimeUnit.MILLISECONDS.sleep(500);
        assertThat(fb.isDone()).as("B no debe completar mientras A mantiene lock de fila").isFalse();
        assertThat(aTermino.get()).isFalse();

        liberar.countDown();
        OutboxReservaStock claimedB = fb.get(10, java.util.concurrent.TimeUnit.SECONDS);
        fa.get(10, java.util.concurrent.TimeUnit.SECONDS);
        pool.shutdownNow();

        assertThat(errorA.get()).isNull();
        // Al liberar A, su tx commitea lease fresco; B no debe reclamar.
        assertThat(claimedB).as("B no debe reclamar: A libero lock con lease fresco y mismo token").isNull();

        OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(enBd.getClaimToken()).isEqualTo(tokenA);
    }

    @Test
    void outboxWorkerAntiguoNoPuedeReservarTrasPerderPropiedad() {
        Usuario usuario = crearUsuario("pgolda"+suf().substring(0,6));
        record Ctx(Long outboxId, Integer pedidoId) {}
        Ctx ctx = tx().execute(status -> {
            Modelo m = new Modelo(); String sx2=suf().substring(0,8); m.setCodigo("MOD-PGOL-"+sx2); m.setNombre("Modelo PGOLDA "+sx2); m.setPrecioBase(new BigDecimal("20")); m.setBasePrecioVenta("PAR"); m.setEstado(true); m = modeloRepo.save(m);
            Talla t = new Talla(); int ord2=198; t.setNombre("T"+suf().substring(0,8)); t.setOrden(ord2); t.setEstado(true); t = tallaRepo.save(t);
            Color co = new Color(); co.setNombre("PGOLD-A-"+suf().substring(0,6)); co.setCodigoHex("#B1B1B1"); co.setEstado(true); co = colorRepo.save(co);
            ProductoVariante v = new ProductoVariante(); v.setModelo(m); v.setTalla(t); v.setColor(co); v.setCodigoSku("SKU-PGOL-"+suf().substring(0,8)); v.setEstado(true); v = varianteRepo.save(v);
            InventarioProducto inv = new InventarioProducto(); inv.setVariante(v); inv.setStockActual(10); inv.setStockMinimo(0); inventarioProductoRepo.save(inv);
            MovimientoProducto mov = new MovimientoProducto(); mov.setVariante(v); mov.setUsuario(usuario); mov.setTipoMovimiento("ENTRADA_AJUSTE"); mov.setCantidad(10); mov.setStockAnterior(0); mov.setStockNuevo(10); mov.setMotivo("old worker pg "+suf().substring(0,4)); mov.setTipoReference("MANUAL"); mov = movimientoProductoRepo.save(mov);
            Cliente c = new Cliente(); c.setTipoDocumento("DNI"); c.setNumeroDocumento("DNI-PGOL-"+suf().substring(0,8)); c.setNombreRazonSocial("Cliente old"); c.setTelefono("1"); c.setEstado(true); c = clienteRepo.save(c);
            Pedido p = new Pedido(); p.setCodigo("PED-PGOL-"+suf().substring(0,8)); p.setCliente(c); p.setUsuario(usuario); p.setEstado("CONFIRMADO"); p.setEstadoAtencion("PENDIENTE"); p.setSubtotal(new BigDecimal("50")); p.setTotal(new BigDecimal("50")); p = pedidoRepo.save(p);
            DetallePedido d = new DetallePedido(); d.setVariante(v); d.setCantidad(5); d.setPrecioOriginal(new BigDecimal("10.00000000")); d.setBasePrecio("PAR"); d.setPrecioUnitario(new BigDecimal("10.00000000")); d.setSubtotal(new BigDecimal("50.00")); p.agregarDetalle(d); p = pedidoRepo.save(p);
            OutboxReservaStock out = new OutboxReservaStock(); out.setIdMovimientoProducto(mov.getIdMovimientoProducto()); out.setIdVariante(v.getIdVariante()); out.setTipoMovimiento("ENTRADA_AJUSTE"); out.setEstado(OutboxReservaStock.ESTADO_PENDIENTE); out.setIntentos(0); out.setCreatedAt(LocalDateTime.now()); out.setUpdatedAt(LocalDateTime.now()); out.setNextAttemptAt(LocalDateTime.now()); out = outboxRepo.save(out);
            return new Ctx(out.getIdOutbox(), p.getIdPedido());
        });

        OutboxReservaStock claimedA = outboxTxService.reclamar(ctx.outboxId(), "worker-A");
        assertThat(claimedA).isNotNull();
        String tokenA = claimedA.getClaimToken();

        // Simula lease vencido y reclamo por B.
        tx().execute(status -> {
            OutboxReservaStock out = outboxRepo.findById(ctx.outboxId()).orElseThrow();
            out.setLockedAt(LocalDateTime.now().minusMinutes(10));
            outboxRepo.save(out);
            return null;
        });
        OutboxReservaStock claimedB = outboxTxService.reclamar(ctx.outboxId(), "worker-B");
        assertThat(claimedB).isNotNull();
        assertThat(claimedB.getClaimToken()).isNotEqualTo(tokenA);

        // A (token viejo) intenta procesar pedido: fencing transaccional debe rechazar y no modificar reservas.
        assertThatThrownBy(() -> reservaPedidoRenovador.renovarPedidoNuevaTxResultado(ctx.pedidoId(), ctx.outboxId(), tokenA))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Propiedad de outbox perdida");

        // A no debe poder marcar procesado/fallido con token viejo.
        assertThat(outboxTxService.marcarProcesado(ctx.outboxId(), tokenA)).isFalse();
        assertThat(outboxTxService.marcarFallido(ctx.outboxId(), tokenA, "no debe")).isFalse();

        OutboxReservaStock enBd = tx().execute(s -> outboxRepo.findById(ctx.outboxId()).orElseThrow());
        assertThat(enBd.getEstado()).isEqualTo("EN_PROCESO");
        assertThat(enBd.getClaimToken()).isEqualTo(claimedB.getClaimToken());
    }
}
