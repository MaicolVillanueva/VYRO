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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

@Service
public class VentaService {

    private final VentaRepository ventaRepo;
    private final PagoClienteRepository pagoRepo;
    private final ClienteRepository clienteRepo;
    private final PedidoRepository pedidoRepo;
    private final ProductoVarianteRepository varianteRepo;
    private final InventarioProductoRepository inventarioRepo;
    private final MovimientoProductoRepository movimientoRepo;
    private final UsuarioRepository usuarioRepo;
    private final ReservaService reservaService;

    public VentaService(VentaRepository ventaRepo,
                        PagoClienteRepository pagoRepo,
                        ClienteRepository clienteRepo,
                        PedidoRepository pedidoRepo,
                        ProductoVarianteRepository varianteRepo,
                        InventarioProductoRepository inventarioRepo,
                        MovimientoProductoRepository movimientoRepo,
                        UsuarioRepository usuarioRepo,
                        ReservaService reservaService) {
        this.ventaRepo = ventaRepo;
        this.pagoRepo = pagoRepo;
        this.clienteRepo = clienteRepo;
        this.pedidoRepo = pedidoRepo;
        this.varianteRepo = varianteRepo;
        this.inventarioRepo = inventarioRepo;
        this.movimientoRepo = movimientoRepo;
        this.usuarioRepo = usuarioRepo;
        this.reservaService = reservaService;
    }

    @Transactional(readOnly = true)
    public List<Venta> listarVentasActivas() {
        List<Venta> ventas = ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");
        ventas.forEach(this::inicializarVenta);
        return ventas;
    }

    @Transactional(readOnly = true)
    public List<Venta> listarVentasConSaldo() {
        return listarVentasActivas().stream()
                .filter(v -> v.getSaldoPendiente().compareTo(BigDecimal.ZERO) > 0)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Venta> listarVentasPorCliente(Integer idCliente) {
        List<Venta> ventas = ventaRepo.findByClienteIdClienteAndEstadoOrderByFechaDesc(idCliente, "ACTIVA");
        ventas.forEach(this::inicializarVenta);
        return ventas;
    }

    @Transactional(readOnly = true)
    public List<PagoCliente> listarUltimosPagos() {
        List<PagoCliente> pagos = pagoRepo.findTop30ByOrderByFechaDesc();
        pagos.forEach(pago -> {
            if (pago.getUsuario() != null) pago.getUsuario().getNombreUsuario();
            if (pago.getVenta() != null) {
                pago.getVenta().getCodigo();
                if (pago.getVenta().getCliente() != null) {
                    pago.getVenta().getCliente().getNombreRazonSocial();
                }
            }
        });
        return pagos;
    }

    @Transactional(readOnly = true)
    public Optional<Pedido> buscarPedido(Integer idPedido) {
        return pedidoRepo.findById(idPedido).map(p -> {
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
            return p;
        });
    }

    @Transactional(readOnly = true)
    public BigDecimal calcularDeudaCliente(Integer idCliente) {
        return listarVentasPorCliente(idCliente).stream()
                .map(Venta::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional(readOnly = true)
    public BigDecimal calcularTotalPorCobrar() {
        return listarVentasActivas().stream()
                .map(Venta::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional(readOnly = true)
    public BigDecimal calcularTotalVendido() {
        return listarVentasActivas().stream()
                .map(Venta::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional
    public void registrarVenta(Integer idCliente, Integer idPedido, String tipoVenta,
                               LocalDate fechaVencimiento, String metodoPagoInicial,
                               BigDecimal pagoInicial, String referenciaInicial,
                               boolean autorizarExcesoCredito,
                               List<Integer> varianteIds, List<Integer> cantidades,
                               List<BigDecimal> precios, String nombreUsuario) {
        registrarVenta(idCliente, idPedido, tipoVenta, fechaVencimiento, metodoPagoInicial,
                pagoInicial, referenciaInicial, autorizarExcesoCredito,
                varianteIds, cantidades, precios, null, nombreUsuario);
    }

    @Transactional
    public void registrarVenta(Integer idCliente, Integer idPedido, String tipoVenta,
                               LocalDate fechaVencimiento, String metodoPagoInicial,
                               BigDecimal pagoInicial, String referenciaInicial,
                               boolean autorizarExcesoCredito,
                               List<Integer> varianteIds, List<Integer> cantidades,
                               List<BigDecimal> precios, List<String> basesPrecio,
                               String nombreUsuario) {
        if (varianteIds == null || varianteIds.isEmpty()) {
            throw new IllegalArgumentException("Debes agregar al menos una zapatilla a la venta.");
        }
        if (varianteIds.size() != cantidades.size() || varianteIds.size() != precios.size()) {
            throw new IllegalArgumentException("El detalle de la venta está incompleto.");
        }

        boolean hayBases = basesPrecio != null && !basesPrecio.isEmpty();
        if (hayBases && basesPrecio.size() != varianteIds.size()) {
            throw new IllegalArgumentException("Las bases de precio del detalle de la venta estǭn incompletas.");
        }

        String tipo = "CREDITO".equalsIgnoreCase(tipoVenta) ? "CREDITO" : "CONTADO";

        Cliente cliente = clienteRepo.findById(idCliente)
                .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado."));
        if (!Boolean.TRUE.equals(cliente.getEstado())) {
            throw new IllegalArgumentException("No se puede vender a un cliente inactivo.");
        }

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        Pedido pedido = null;
        if (idPedido != null) {
            pedido = pedidoRepo.findByIdForUpdate(idPedido)
                    .orElseThrow(() -> new IllegalArgumentException("Pedido no encontrado."));
            if ("CANCELADO".equals(pedido.getEstado())) {
                throw new IllegalArgumentException("No se puede vender un pedido cancelado.");
            }
            if ("ENTREGADO".equals(pedido.getEstado())
                    || ReservaService.ATENCION_ENTREGADO.equals(pedido.getEstadoAtencion())) {
                throw new IllegalArgumentException("El pedido ya fue entregado.");
            }
            if (pedido.getCliente() != null
                    && !pedido.getCliente().getIdCliente().equals(idCliente)) {
                throw new IllegalArgumentException(
                        "La venta de un pedido debe registrarse para el mismo cliente del pedido.");
            }
        }

        Venta venta = new Venta();
        venta.setCliente(cliente);
        venta.setUsuario(usuario);
        venta.setPedido(pedido);
        venta.setCodigo(generarCodigoVenta());
        venta.setTipoVenta(tipo);
        venta.setEstado("ACTIVA");

        BigDecimal total = BigDecimal.ZERO;
        List<DetalleVenta> detalles = new ArrayList<>();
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
                    .orElseThrow(() -> new IllegalArgumentException("Variante no encontrada."));

            String base = hayBases && i < basesPrecio.size()
                    ? CalculadoraConsumo.normalizarBase(basesPrecio.get(i))
                    : CalculadoraConsumo.BASE_PAR;
            BigDecimal precioOriginal = precio.setScale(CalculadoraConsumo.ESCALA_COSTO,
                    java.math.RoundingMode.HALF_UP);
            BigDecimal precioUnitario = PrecioVentaCalculator.precioPorPar(precioOriginal, base);

            DetalleVenta det = new DetalleVenta();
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

        Map<Integer, Integer> cantidadesPorVariante = new HashMap<>();
        for (DetalleVenta det : detalles) {
            cantidadesPorVariante.merge(det.getVariante().getIdVariante(), det.getCantidad(), Integer::sum);
        }

        if (pedido != null) {
            Map<Integer, Integer> cantidadesPedido = new HashMap<>();
            for (DetallePedido det : pedido.getDetalles()) {
                cantidadesPedido.merge(det.getVariante().getIdVariante(), det.getCantidad(), Integer::sum);
            }
            if (!cantidadesPedido.equals(cantidadesPorVariante)) {
                throw new IllegalArgumentException(
                        "La venta vinculada debe incluir exactamente los productos y cantidades del pedido. "
                        + "Las entregas parciales no están soportadas.");
            }
            if (!reservaService.pedidoCubierto(pedido.getIdPedido())) {
                throw new IllegalArgumentException(
                        "El pedido no está completamente reservado. No se puede registrar la venta vinculada "
                        + "hasta completar la reserva; las entregas parciales no están soportadas.");
            }
        }

        // Bloquea las filas de inventario en orden de variante para que dos
        // ventas concurrentes del mismo SKU no puedan sobrevender.
        Map<Integer, InventarioProducto> inventarios = new TreeMap<>();
        for (Integer idVariante : cantidadesPorVariante.keySet()) {
            InventarioProducto inv = inventarioRepo.findByVarianteIdVarianteForUpdate(idVariante)
                    .orElseThrow(() -> new IllegalArgumentException("Sin inventario para la variante " + idVariante));
            inventarios.put(idVariante, inv);
        }

        for (Map.Entry<Integer, Integer> linea : cantidadesPorVariante.entrySet()) {
            Integer idVariante = linea.getKey();
            int solicitado = linea.getValue();
            InventarioProducto inv = inventarios.get(idVariante);
            int stock = inv.getStockActual();
            if (stock < solicitado) {
                throw new IllegalArgumentException(
                        "Stock insuficiente para " + inv.getVariante().getCodigoSku()
                        + " (Disponible: " + stock + ", Solicitado: " + solicitado + ").");
            }
            if (pedido == null) {
                int reservado = reservaService.reservadoActivoDeOtros(idVariante, null);
                int disponible = Math.max(stock - reservado, 0);
                if (solicitado > disponible) {
                    throw new IllegalArgumentException(
                            "Stock insuficiente para " + inv.getVariante().getCodigoSku()
                            + " (Disponible libre: " + disponible + ", reservado para pedidos: " + reservado
                            + ", Solicitado: " + solicitado + ").");
                }
            }
        }

        // Vuelve a validar la cobertura dentro de la misma transacción y con
        // las filas de inventario bloqueadas.
        if (pedido != null && !reservaService.pedidoCubierto(pedido.getIdPedido())) {
            throw new IllegalArgumentException(
                    "Las reservas del pedido cambiaron durante la venta. Vuelve a intentarlo.");
        }

        List<BigDecimal> subtotales = PrecioVentaCalculator.distribuirSubtotales(lineas);
        for (int i = 0; i < detalles.size(); i++) {
            DetalleVenta det = detalles.get(i);
            det.setSubtotal(subtotales.get(i));
            venta.agregarDetalle(det);
            total = total.add(subtotales.get(i));
        }

        venta.setSubtotal(total);
        venta.setTotal(total);

        // Validar monto inicial y límite de crédito
        BigDecimal abono = (pagoInicial != null) ? pagoInicial : BigDecimal.ZERO;
        if (abono.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El pago inicial no puede ser negativo.");
        }

        if ("CONTADO".equals(tipo)) {
            venta.setFechaVencimiento(null);
            venta.setEstadoPago("PAGADO");
            abono = total;
        } else {
            if (abono.compareTo(total) > 0) {
                throw new IllegalArgumentException("El pago inicial no puede superar el total de la venta.");
            }
            BigDecimal deudaActual = calcularDeudaCliente(cliente.getIdCliente());
            BigDecimal deudaNueva = deudaActual.add(total.subtract(abono));

            if (!autorizarExcesoCredito && deudaNueva.compareTo(cliente.getLimiteCredito()) > 0) {
                throw new IllegalArgumentException(
                        "La venta excede el límite de crédito del cliente (Límite: S/ " + cliente.getLimiteCredito()
                        + ", Deuda actual: S/ " + deudaActual
                        + ", Quedaría en: S/ " + deudaNueva
                        + "). Marca 'Autorizar exceso de crédito' si deseas aprobarla."
                );
            }

            LocalDate vencimiento = (fechaVencimiento != null)
                    ? fechaVencimiento
                    : LocalDate.now().plusDays(cliente.getDiasCredito() > 0 ? cliente.getDiasCredito() : 7);
            venta.setFechaVencimiento(vencimiento);

            if (abono.compareTo(total) == 0) {
                venta.setEstadoPago("PAGADO");
            } else if (abono.compareTo(BigDecimal.ZERO) > 0) {
                venta.setEstadoPago("PARCIAL");
            } else {
                venta.setEstadoPago("PENDIENTE");
            }
        }

        // Guardar venta primero para obtener idVenta
        venta = ventaRepo.save(venta);

        // Descontar stock y registrar historial dentro de la misma transacción.
        // Las filas ya fueron bloqueadas y validadas antes de guardar la venta.
        for (DetalleVenta det : detalles) {
            InventarioProducto inv = inventarios.get(det.getVariante().getIdVariante());

            int stockAnterior = inv.getStockActual();
            int stockNuevo = stockAnterior - det.getCantidad();

            inv.setStockActual(stockNuevo);
            inv.setFechaActualizacion(LocalDateTime.now());
            inventarioRepo.save(inv);

            MovimientoProducto mov = new MovimientoProducto();
            mov.setVariante(det.getVariante());
            mov.setUsuario(usuario);
            mov.setTipoMovimiento("SALIDA_VENTA");
            mov.setCantidad(det.getCantidad());
            mov.setStockAnterior(stockAnterior);
            mov.setStockNuevo(stockNuevo);
            mov.setMotivo("Venta " + venta.getCodigo() + " - " + cliente.getNombreRazonSocial());
            mov.setTipoReference("VENTA");
            mov.setIdReferencia(venta.getIdVenta());
            movimientoRepo.save(mov);
        }

        // Registrar pago inicial (total si es CONTADO, o adelanto si es CREDITO)
        if (abono.compareTo(BigDecimal.ZERO) > 0) {
            PagoCliente pago = new PagoCliente();
            pago.setVenta(venta);
            pago.setUsuario(usuario);
            pago.setMonto(abono);
            pago.setMetodoPago(metodoPagoInicial != null && !metodoPagoInicial.isBlank() ? metodoPagoInicial : "EFECTIVO");
            pago.setReferencia(referenciaInicial != null && !referenciaInicial.isBlank() ? referenciaInicial.trim() : null);
            pago.setObservacion("CONTADO".equals(tipo) ? "Pago al contado" : "Adelanto inicial en venta al crédito");
            pagoRepo.save(pago);
        }

        // Si provenía de un pedido, se consumen las reservas al entregar.
        if (pedido != null) {
            pedido.setEstado("ENTREGADO");
            pedido.setFechaEntregaReal(LocalDateTime.now());
            pedidoRepo.save(pedido);
            reservaService.consumirPedido(pedido.getIdPedido(), "Venta " + venta.getCodigo());
        }
    }

    @Transactional
    public void registrarPago(Integer idVenta, BigDecimal monto, String metodoPago,
                              String referencia, String observacion, String nombreUsuario) {
        if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto del abono debe ser mayor a cero.");
        }
        if (metodoPago == null || metodoPago.isBlank()) {
            throw new IllegalArgumentException("Debe indicar el metodo de pago.");
        }

        Venta venta = ventaRepo.findByIdForUpdate(idVenta)
                .orElseThrow(() -> new IllegalArgumentException("Venta no encontrada."));
        if (!"ACTIVA".equals(venta.getEstado())) {
            throw new IllegalArgumentException("No se pueden registrar pagos en una venta anulada.");
        }

        BigDecimal saldoActual = venta.getSaldoPendiente();
        if (saldoActual.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Esta venta ya se encuentra pagada en su totalidad.");
        }
        if (monto.compareTo(saldoActual) > 0) {
            throw new IllegalArgumentException("El monto ingresado (S/ " + monto + ") supera el saldo pendiente (S/ " + saldoActual + ").");
        }

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        PagoCliente pago = new PagoCliente();
        pago.setVenta(venta);
        pago.setUsuario(usuario);
        pago.setMonto(monto);
        pago.setMetodoPago(metodoPago.trim().toUpperCase());
        pago.setReferencia(referencia != null && !referencia.isBlank() ? referencia.trim() : null);
        pago.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        pagoRepo.save(pago);

        BigDecimal nuevoSaldo = saldoActual.subtract(monto);
        venta.setEstadoPago(nuevoSaldo.compareTo(BigDecimal.ZERO) <= 0 ? "PAGADO" : "PARCIAL");
        ventaRepo.save(venta);
    }

    private void inicializarVenta(Venta venta) {
        if (venta == null) return;
        if (venta.getCliente() != null) venta.getCliente().getNombreRazonSocial();
        if (venta.getUsuario() != null) venta.getUsuario().getNombreUsuario();
        venta.getPagos().forEach(p -> {
            if (p.getUsuario() != null) p.getUsuario().getNombreUsuario();
        });
        venta.getDetalles().forEach(d -> {
            if (d.getVariante() != null) {
                d.getVariante().getCodigoSku();
                if (d.getVariante().getModelo() != null) d.getVariante().getModelo().getNombre();
                if (d.getVariante().getTalla() != null) d.getVariante().getTalla().getNombre();
                if (d.getVariante().getColor() != null) d.getVariante().getColor().getNombre();
            }
        });
    }

    private String generarCodigoVenta() {
        long numero = ventaRepo.count() + 1;
        String codigo = String.format("VTA-%04d", numero);
        while (ventaRepo.existsByCodigo(codigo)) {
            numero++;
            codigo = String.format("VTA-%04d", numero);
        }
        return codigo;
    }
}