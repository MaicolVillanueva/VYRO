package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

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

    public VentaService(VentaRepository ventaRepo,
                        PagoClienteRepository pagoRepo,
                        ClienteRepository clienteRepo,
                        PedidoRepository pedidoRepo,
                        ProductoVarianteRepository varianteRepo,
                        InventarioProductoRepository inventarioRepo,
                        MovimientoProductoRepository movimientoRepo,
                        UsuarioRepository usuarioRepo) {
        this.ventaRepo = ventaRepo;
        this.pagoRepo = pagoRepo;
        this.clienteRepo = clienteRepo;
        this.pedidoRepo = pedidoRepo;
        this.varianteRepo = varianteRepo;
        this.inventarioRepo = inventarioRepo;
        this.movimientoRepo = movimientoRepo;
        this.usuarioRepo = usuarioRepo;
    }

    public List<Venta> listarVentasActivas() {
        return ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");
    }

    public List<Venta> listarVentasConSaldo() {
        return listarVentasActivas().stream()
                .filter(v -> v.getSaldoPendiente().compareTo(BigDecimal.ZERO) > 0)
                .toList();
    }

    public List<Venta> listarVentasPorCliente(Integer idCliente) {
        return ventaRepo.findByClienteIdClienteAndEstadoOrderByFechaDesc(idCliente, "ACTIVA");
    }

    public List<PagoCliente> listarUltimosPagos() {
        return pagoRepo.findTop30ByOrderByFechaDesc();
    }

    public Optional<Pedido> buscarPedido(Integer idPedido) {
        return pedidoRepo.findById(idPedido);
    }

    public BigDecimal calcularDeudaCliente(Integer idCliente) {
        return listarVentasPorCliente(idCliente).stream()
                .map(Venta::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal calcularTotalPorCobrar() {
        return listarVentasActivas().stream()
                .map(Venta::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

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
        if (varianteIds == null || varianteIds.isEmpty()) {
            throw new IllegalArgumentException("Debes agregar al menos una zapatilla a la venta.");
        }
        if (varianteIds.size() != cantidades.size() || varianteIds.size() != precios.size()) {
            throw new IllegalArgumentException("El detalle de la venta está incompleto.");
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
            pedido = pedidoRepo.findById(idPedido)
                    .orElseThrow(() -> new IllegalArgumentException("Pedido no encontrado."));
            if ("CANCELADO".equals(pedido.getEstado())) {
                throw new IllegalArgumentException("No se puede vender un pedido cancelado.");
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

            BigDecimal subtotalLinea = precio.multiply(BigDecimal.valueOf(cantidad));

            DetalleVenta det = new DetalleVenta();
            det.setVariante(variante);
            det.setCantidad(cantidad);
            det.setPrecioUnitario(precio);
            det.setSubtotal(subtotalLinea);

            venta.agregarDetalle(det);
            total = total.add(subtotalLinea);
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

        // Descontar stock y registrar historial dentro de la misma transacción
        for (DetalleVenta det : venta.getDetalles()) {
            InventarioProducto inv = inventarioRepo.findByVarianteIdVariante(det.getVariante().getIdVariante())
                    .orElseThrow(() -> new IllegalArgumentException("Sin inventario para " + det.getVariante().getCodigoSku()));

            if (inv.getStockActual() < det.getCantidad()) {
                throw new IllegalArgumentException(
                        "Stock insuficiente para " + det.getVariante().getCodigoSku()
                        + " (Disponible: " + inv.getStockActual() + ", Solicitado: " + det.getCantidad() + ")."
                );
            }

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

        // Si provenía de un pedido, actualizar estado del pedido a ENTREGADO
        if (pedido != null) {
            pedido.setEstado("ENTREGADO");
            pedidoRepo.save(pedido);
        }
    }

    @Transactional
    public void registrarPago(Integer idVenta, BigDecimal monto, String metodoPago,
                              String referencia, String observacion, String nombreUsuario) {
        if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto del abono debe ser mayor a cero.");
        }

        Venta venta = ventaRepo.findById(idVenta)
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