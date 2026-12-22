package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.util.CalculadoraConsumo;
import com.vyro.app.util.PrecioVentaCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class PedidoService {

    private static final Set<String> ESTADOS_VALIDOS = Set.of(
            "PENDIENTE", "CONFIRMADO", "EN_PRODUCCION", "LISTO", "ENTREGADO", "CANCELADO"
    );

    private final PedidoRepository pedidoRepo;
    private final ClienteRepository clienteRepo;
    private final ProductoVarianteRepository varianteRepo;
    private final UsuarioRepository usuarioRepo;
    private final ReservaService reservaService;
    private final CatalogoService catalogoService;

    public PedidoService(PedidoRepository pedidoRepo,
                         ClienteRepository clienteRepo,
                         ProductoVarianteRepository varianteRepo,
                         UsuarioRepository usuarioRepo,
                         ReservaService reservaService,
                         CatalogoService catalogoService) {
        this.pedidoRepo = pedidoRepo;
        this.clienteRepo = clienteRepo;
        this.varianteRepo = varianteRepo;
        this.usuarioRepo = usuarioRepo;
        this.reservaService = reservaService;
        this.catalogoService = catalogoService;
    }

    @Transactional(readOnly = true)
    public List<Pedido> listarPedidos() {
        List<Pedido> pedidos = pedidoRepo.findAllByOrderByFechaPedidoDesc();
        pedidos.forEach(p -> {
            if (p.getCliente() != null) p.getCliente().getNombreRazonSocial();
            if (p.getUsuario() != null) p.getUsuario().getNombreUsuario();
            p.getDetalles().forEach(d -> {
                if (d.getVariante() != null) {
                    d.getVariante().getCodigoSku();
                    if (d.getVariante().getModelo() != null) d.getVariante().getModelo().getNombre();
                    if (d.getVariante().getTalla() != null) d.getVariante().getTalla().getNombre();
                    if (d.getVariante().getColor() != null) d.getVariante().getColor().getNombre();
                }
            });
        });
        return pedidos;
    }

    @Transactional
    public void crearPedido(Integer idCliente, LocalDate fechaEntregaEstimada, String observacion,
                            List<Integer> varianteIds, List<Integer> cantidades,
                            List<BigDecimal> precios, String nombreUsuario) {
        crearPedido(idCliente, fechaEntregaEstimada, observacion,
                varianteIds, cantidades, precios, null, nombreUsuario);
    }

    @Transactional
    public void crearPedido(Integer idCliente, LocalDate fechaEntregaEstimada, String observacion,
                            List<Integer> varianteIds, List<Integer> cantidades,
                            List<BigDecimal> precios, List<String> basesPrecio,
                            String nombreUsuario) {
        if (varianteIds == null || varianteIds.isEmpty()) {
            throw new IllegalArgumentException("Debes agregar al menos una zapatilla al pedido.");
        }
        if (varianteIds.size() != cantidades.size() || varianteIds.size() != precios.size()) {
            throw new IllegalArgumentException("Los datos del detalle del pedido están incompletos.");
        }

        boolean hayBases = basesPrecio != null && !basesPrecio.isEmpty();
        if (hayBases && basesPrecio.size() != varianteIds.size()) {
            throw new IllegalArgumentException("Las bases de precio del detalle del pedido estǭn incompletas.");
        }

        Cliente cliente = clienteRepo.findById(idCliente)
                .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado."));
        if (!Boolean.TRUE.equals(cliente.getEstado())) {
            throw new IllegalArgumentException("No se puede registrar un pedido para un cliente inactivo.");
        }

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        Pedido pedido = new Pedido();
        pedido.setCliente(cliente);
        pedido.setUsuario(usuario);
        pedido.setCodigo(generarCodigoPedido());
        pedido.setFechaEntregaEstimada(fechaEntregaEstimada);
        pedido.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        pedido.setEstado("PENDIENTE");

        BigDecimal total = BigDecimal.ZERO;
        List<DetallePedido> detalles = new ArrayList<>();
        List<PrecioVentaCalculator.LineaPrecio> lineas = new ArrayList<>();

        for (int i = 0; i < varianteIds.size(); i++) {
            Integer idVariante = varianteIds.get(i);
            Integer cantidad = cantidades.get(i);
            BigDecimal precio = precios.get(i);

            if (idVariante == null || cantidad == null || cantidad <= 0) {
                throw new IllegalArgumentException("Todas las líneas deben tener variante y cantidad mayor a cero.");
            }
            if (precio == null || precio.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("El precio unitario no puede ser negativo.");
            }

            ProductoVariante variante = varianteRepo.findById(idVariante)
                    .orElseThrow(() -> new IllegalArgumentException("Variante de producto no encontrada."));

            String base = hayBases && i < basesPrecio.size()
                    ? CalculadoraConsumo.normalizarBase(basesPrecio.get(i))
                    : CalculadoraConsumo.BASE_PAR;
            BigDecimal precioOriginal = precio.setScale(CalculadoraConsumo.ESCALA_COSTO,
                    java.math.RoundingMode.HALF_UP);
            BigDecimal precioUnitario = PrecioVentaCalculator.precioPorPar(precioOriginal, base);

            DetallePedido det = new DetallePedido();
            det.setVariante(variante);
            det.setCantidad(cantidad);
            det.setPrecioOriginal(precioOriginal);
            det.setBasePrecio(base);
            det.setPrecioUnitario(precioUnitario);
            detalles.add(det);

            String referencia = variante.getModelo() != null
                    ? String.valueOf(variante.getModelo().getIdModelo())
                    : String.valueOf(variante.getIdVariante());
            lineas.add(new PrecioVentaCalculator.LineaPrecio(referencia, cantidad, precioOriginal, base));
        }

        List<BigDecimal> subtotales = PrecioVentaCalculator.distribuirSubtotales(lineas);
        for (int i = 0; i < detalles.size(); i++) {
            DetallePedido det = detalles.get(i);
            det.setSubtotal(subtotales.get(i));
            pedido.agregarDetalle(det);
            total = total.add(subtotales.get(i));
        }

        pedido.setSubtotal(total);
        pedido.setTotal(total);
        pedidoRepo.save(pedido);

        // El stock existente se separa inmediatamente. La reserva no descuenta:
        // solo deja el pedido listo para entrega cuando está cubierto.
        reservaService.reservarPedido(pedido);
    }

    @Transactional
    public void cambiarEstado(Integer idPedido, String nuevoEstado) {
        if (!ESTADOS_VALIDOS.contains(nuevoEstado)) {
            throw new IllegalArgumentException("Estado de pedido no válido.");
        }
        Pedido pedido = pedidoRepo.findByIdForUpdate(idPedido)
                .orElseThrow(() -> new IllegalArgumentException("Pedido no encontrado."));

        if ("ENTREGADO".equals(pedido.getEstado())) {
            throw new IllegalArgumentException("No se puede cambiar el estado de un pedido ya entregado.");
        }
        if ("CANCELADO".equals(pedido.getEstado())) {
            throw new IllegalArgumentException("No se puede cambiar el estado de un pedido cancelado.");
        }

        if ("ENTREGADO".equals(nuevoEstado)) {
            String usuario = pedido.getUsuario() != null ? pedido.getUsuario().getNombreUsuario() : "sistema";
            entregarPedido(idPedido, usuario);
            return;
        }

        pedido.setEstado(nuevoEstado);
        if ("CANCELADO".equals(nuevoEstado)) {
            reservaService.liberarPedido(idPedido, "Pedido cancelado");
            pedido.setEstadoAtencion(ReservaService.ATENCION_CANCELADO);
        }
        pedidoRepo.save(pedido);
        reservaService.actualizarEstadoAtencion(pedido);
    }

    /**
     * Entrega real del pedido: descuenta stock físico y consume las reservas.
     * Cambiar el estado a ENTREGADO delega en este método para no saltarse el
     * inventario.
     */
    @Transactional
    public void entregarPedido(Integer idPedido, String nombreUsuario) {
        Pedido pedido = pedidoRepo.findByIdForUpdate(idPedido)
                .orElseThrow(() -> new IllegalArgumentException("Pedido no encontrado."));
        if ("CANCELADO".equals(pedido.getEstado())) {
            throw new IllegalArgumentException("No se puede entregar un pedido cancelado.");
        }
        if ("ENTREGADO".equals(pedido.getEstado())) {
            throw new IllegalArgumentException("El pedido ya fue entregado.");
        }
        if (pedido.getDetalles() == null || pedido.getDetalles().isEmpty()) {
            throw new IllegalArgumentException("El pedido no tiene productos para entregar.");
        }
        if (!reservaService.pedidoCubierto(idPedido)) {
            throw new IllegalArgumentException(
                    "El pedido no está cubierto por reservas de stock. No se puede entregar hasta completar la reserva; "
                    + "las entregas parciales no están soportadas.");
        }

        List<DetallePedido> detallesEntrega = new ArrayList<>(pedido.getDetalles());
        detallesEntrega.sort(java.util.Comparator.comparing(
                (DetallePedido d) -> d.getVariante() != null ? d.getVariante().getIdVariante() : Integer.MAX_VALUE,
                java.util.Comparator.nullsLast(Integer::compareTo)));
        for (DetallePedido detalle : detallesEntrega) {
            catalogoService.registrarMovimiento(
                    detalle.getVariante().getIdVariante(),
                    "SALIDA_ENTREGA_PEDIDO",
                    detalle.getCantidad(),
                    "Entrega del pedido " + pedido.getCodigo() + " a "
                            + (pedido.getCliente() != null ? pedido.getCliente().getNombreRazonSocial() : ""),
                    nombreUsuario
            );
        }

        pedido.setEstado("ENTREGADO");
        pedido.setFechaEntregaReal(LocalDateTime.now());
        pedidoRepo.save(pedido);
        reservaService.consumirPedido(idPedido, "Entrega del pedido " + pedido.getCodigo());
    }

    private String generarCodigoPedido() {
        long numero = pedidoRepo.count() + 1;
        String codigo = String.format("PED-%04d", numero);
        while (pedidoRepo.existsByCodigo(codigo)) {
            numero++;
            codigo = String.format("PED-%04d", numero);
        }
        return codigo;
    }
}