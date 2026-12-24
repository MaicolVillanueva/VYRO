package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.service.ReservaService;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Fixture unico (por UUID) para pruebas del outbox de renovacion de reservas.
 * Sirve tanto para H2 (ddl-auto=create-drop) como para PostgreSQL persistente.
 */
final class OutboxPruebaFixture {

    private final TransactionTemplate tx;
    private final ReservaService reservaService;
    private final RolRepository rolRepo;
    private final UsuarioRepository usuarioRepo;
    private final ClienteRepository clienteRepo;
    private final ModeloRepository modeloRepo;
    private final TallaRepository tallaRepo;
    private final ColorRepository colorRepo;
    private final ProductoVarianteRepository varianteRepo;
    private final InventarioProductoRepository inventarioRepo;
    private final MovimientoProductoRepository movimientoRepo;
    private final PedidoRepository pedidoRepo;
    private final OutboxReservaStockRepository outboxRepo;

    OutboxPruebaFixture(PlatformTransactionManager txManager,
                        ReservaService reservaService,
                        RolRepository rolRepo,
                        UsuarioRepository usuarioRepo,
                        ClienteRepository clienteRepo,
                        ModeloRepository modeloRepo,
                        TallaRepository tallaRepo,
                        ColorRepository colorRepo,
                        ProductoVarianteRepository varianteRepo,
                        InventarioProductoRepository inventarioRepo,
                        MovimientoProductoRepository movimientoRepo,
                        PedidoRepository pedidoRepo,
                        OutboxReservaStockRepository outboxRepo) {
        this.tx = new TransactionTemplate(txManager);
        this.reservaService = reservaService;
        this.rolRepo = rolRepo;
        this.usuarioRepo = usuarioRepo;
        this.clienteRepo = clienteRepo;
        this.modeloRepo = modeloRepo;
        this.tallaRepo = tallaRepo;
        this.colorRepo = colorRepo;
        this.varianteRepo = varianteRepo;
        this.inventarioRepo = inventarioRepo;
        this.movimientoRepo = movimientoRepo;
        this.pedidoRepo = pedidoRepo;
        this.outboxRepo = outboxRepo;
    }

    String suf() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }

    TransactionTemplate tx() {
        return tx;
    }

    Usuario crearUsuario(String pref) {
        String s = pref + suf();
        return tx.execute(status -> {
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
            u.setNombreUsuario(s);
            u.setCorreo(s.toLowerCase() + "@vyro.local");
            u.setPasswordHash("x");
            u.setRol(rol);
            u.setEstado(true);
            return usuarioRepo.save(u);
        });
    }

    record VarianteStock(Integer varianteId, Long movimientoId) {}

    /** Crea modelo/talla/color/variante/inventario y un movimiento de entrada para el outbox. */
    VarianteStock crearVarianteYStock(Usuario u, String tag, int stock) {
        String s = suf();
        return tx.execute(status -> {
            Modelo m = new Modelo();
            m.setCodigo("M-" + tag + "-" + s);
            m.setNombre("Modelo " + tag + " " + s);
            m.setPrecioBase(new BigDecimal("20"));
            m.setBasePrecioVenta("PAR");
            m.setEstado(true);
            m = modeloRepo.save(m);

            Talla t = new Talla();
            t.setNombre("T" + s.substring(0, 8));
            t.setOrden(180 + (int) (Math.abs(s.hashCode()) % 100));
            t.setEstado(true);
            t = tallaRepo.save(t);

            Color co = new Color();
            co.setNombre("C-" + tag + "-" + s.substring(0, 6));
            co.setCodigoHex("#8899AA");
            co.setEstado(true);
            co = colorRepo.save(co);

            ProductoVariante v = new ProductoVariante();
            v.setModelo(m);
            v.setTalla(t);
            v.setColor(co);
            v.setCodigoSku("S-" + tag + "-" + s);
            v.setEstado(true);
            v = varianteRepo.save(v);

            InventarioProducto inv = new InventarioProducto();
            inv.setVariante(v);
            inv.setStockActual(stock);
            inv.setStockMinimo(0);
            inventarioRepo.save(inv);

            MovimientoProducto mov = new MovimientoProducto();
            mov.setVariante(v);
            mov.setUsuario(u);
            mov.setTipoMovimiento("ENTRADA_AJUSTE");
            mov.setCantidad(stock);
            mov.setStockAnterior(0);
            mov.setStockNuevo(stock);
            mov.setMotivo("outbox test " + tag + " " + s);
            mov.setTipoReference("MANUAL");
            mov = movimientoRepo.save(mov);

            return new VarianteStock(v.getIdVariante(), mov.getIdMovimientoProducto());
        });
    }

    Long crearOutbox(Usuario u, VarianteStock vs) {
        return tx.execute(status -> {
            LocalDateTime ahora = LocalDateTime.now();
            OutboxReservaStock out = new OutboxReservaStock();
            out.setIdMovimientoProducto(vs.movimientoId());
            out.setIdVariante(vs.varianteId());
            out.setTipoMovimiento("ENTRADA_AJUSTE");
            out.setEstado(OutboxReservaStock.ESTADO_PENDIENTE);
            out.setIntentos(0);
            out.setCreatedAt(ahora);
            out.setUpdatedAt(ahora);
            out.setNextAttemptAt(ahora.minusSeconds(1));
            out = outboxRepo.save(out);
            return out.getIdOutbox();
        });
    }

    record PedidoCtx(Integer pedidoId, Integer detalleId) {}

    PedidoCtx crearPedido(Usuario u, Integer varianteId, int cantidad) {
        return crearPedido(u, varianteId, cantidad, null);
    }

    /**
     * Crea un pedido; si se indica fechaPedido, la asigna (via reflexion, solo en tests)
     * para controlar el orden de fecha_pedido en PostgreSQL con datos persistentes.
     */
    PedidoCtx crearPedido(Usuario u, Integer varianteId, int cantidad, LocalDateTime fechaPedido) {
        String s = suf();
        return tx.execute(status -> {
            Cliente c = new Cliente();
            c.setTipoDocumento("DNI");
            c.setNumeroDocumento("D" + s);
            c.setNombreRazonSocial("Cliente " + s);
            c.setTelefono("1");
            c.setEstado(true);
            c = clienteRepo.save(c);

            ProductoVariante v = varianteRepo.findById(varianteId).orElseThrow();
            Pedido p = new Pedido();
            p.setCodigo("P-" + s);
            p.setCliente(c);
            p.setUsuario(u);
            p.setEstado("CONFIRMADO");
            p.setEstadoAtencion("PENDIENTE_PRODUCCION");
            if (fechaPedido != null) {
                try {
                    var campo = Pedido.class.getDeclaredField("fechaPedido");
                    campo.setAccessible(true);
                    campo.set(p, fechaPedido);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("No se pudo fijar fechaPedido en fixture de test", e);
                }
            }
            p.setSubtotal(new BigDecimal("40"));
            p.setTotal(new BigDecimal("40"));
            DetallePedido d = new DetallePedido();
            d.setVariante(v);
            d.setCantidad(cantidad);
            d.setPrecioOriginal(new BigDecimal("20.00000000"));
            d.setBasePrecio("PAR");
            d.setPrecioUnitario(new BigDecimal("20.00000000"));
            d.setSubtotal(new BigDecimal("40.00"));
            p.agregarDetalle(d);
            p = pedidoRepo.save(p);
            return new PedidoCtx(p.getIdPedido(), d.getIdDetallePedido());
        });
    }

    /** Fuerza expiracion del lease en una transaccion independiente (para simular robo de propiedad). */
    void forzarExpiracionLease(Long outboxId) {
        tx.executeWithoutResult(status -> {
            OutboxReservaStock out = outboxRepo.findById(outboxId).orElseThrow();
            out.setLockedAt(LocalDateTime.now().minusMinutes(10));
            outboxRepo.save(out);
        });
    }

    OutboxReservaStock outbox(Long outboxId) {
        return tx.execute(status -> outboxRepo.findById(outboxId).orElseThrow());
    }

    int reservadoActivoDetalle(Integer detalleId) {
        Integer r = tx.execute(status -> reservaService.reservadoActivoDetalle(detalleId));
        return r == null ? 0 : r;
    }
}
