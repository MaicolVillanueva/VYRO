package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class DevolucionService {

    private static final DateTimeFormatter FMT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<String> CONDICIONES_VALIDAS = Set.of("BUEN_ESTADO", "REPARABLE", "DEFECTUOSO");

    private final DevolucionClienteRepository devolucionRepo;
    private final VentaRepository ventaRepo;
    private final InventarioProductoRepository inventarioRepo;
    private final MovimientoProductoRepository movimientoRepo;
    private final UsuarioRepository usuarioRepo;

    public DevolucionService(DevolucionClienteRepository devolucionRepo,
                             VentaRepository ventaRepo,
                             InventarioProductoRepository inventarioRepo,
                             MovimientoProductoRepository movimientoRepo,
                             UsuarioRepository usuarioRepo) {
        this.devolucionRepo = devolucionRepo;
        this.ventaRepo = ventaRepo;
        this.inventarioRepo = inventarioRepo;
        this.movimientoRepo = movimientoRepo;
        this.usuarioRepo = usuarioRepo;
    }

    public List<DevolucionCliente> listarTodas() {
        return devolucionRepo.findAllByOrderByFechaDesc();
    }

    /**
     * Construye datos planos de ventas activas con la cantidad aún disponible para devolver por variante.
     */
    public List<VentaOpcionDto> listarVentasParaDevolucion() {
        List<Venta> ventas = ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");
        List<DevolucionCliente> devoluciones = devolucionRepo.findAllByOrderByFechaDesc();

        Map<String, Integer> yaDevueltoMap = new HashMap<>();
        for (DevolucionCliente dev : devoluciones) {
            Integer idVenta = dev.getVenta().getIdVenta();
            for (DetalleDevolucion det : dev.getDetalles()) {
                String key = idVenta + "-" + det.getVariante().getIdVariante();
                yaDevueltoMap.merge(key, det.getCantidad(), Integer::sum);
            }
        }

        List<VentaOpcionDto> resultado = new ArrayList<>();
        for (Venta v : ventas) {
            // Agrupar cantidades si la misma variante apareció más de una vez en la venta
            Map<Integer, Integer> vendidoPorVar = new LinkedHashMap<>();
            Map<Integer, ProductoVariante> varInfo = new HashMap<>();
            Map<Integer, BigDecimal> precioPorVar = new HashMap<>();

            for (DetalleVenta dv : v.getDetalles()) {
                Integer idVar = dv.getVariante().getIdVariante();
                vendidoPorVar.merge(idVar, dv.getCantidad(), Integer::sum);
                varInfo.putIfAbsent(idVar, dv.getVariante());
                precioPorVar.putIfAbsent(idVar, dv.getPrecioUnitario());
            }

            List<LineaVentaDto> lineas = new ArrayList<>();
            for (Map.Entry<Integer, Integer> entry : vendidoPorVar.entrySet()) {
                Integer idVar = entry.getKey();
                int vendidos = entry.getValue();
                int yaDev = yaDevueltoMap.getOrDefault(v.getIdVenta() + "-" + idVar, 0);
                int disp = Math.max(vendidos - yaDev, 0);

                if (disp > 0) {
                    ProductoVariante pv = varInfo.get(idVar);
                    String desc = pv.getModelo().getNombre() + " T" + pv.getTalla().getNombre() + " " + pv.getColor().getNombre();
                    lineas.add(new LineaVentaDto(
                            idVar,
                            pv.getCodigoSku(),
                            desc,
                            vendidos,
                            yaDev,
                            disp,
                            precioPorVar.get(idVar)
                    ));
                }
            }

            if (!lineas.isEmpty()) {
                resultado.add(new VentaOpcionDto(
                        v.getIdVenta(),
                        v.getCodigo(),
                        v.getCliente().getNombreRazonSocial(),
                        v.getFecha().format(FMT_FECHA),
                        v.getTotal(),
                        v.getSaldoPendiente(),
                        lineas
                ));
            }
        }
        return resultado;
    }

    @Transactional
    public void registrarOperacion(Integer idVenta, String tipoOperacion, Integer idVarianteDevuelta,
                                   Integer idVarianteCambio, Integer cantidad, String condicionProducto,
                                   boolean ajustarSaldoVenta, String motivo, String observacion,
                                   String nombreUsuario) {
        if (cantidad == null || cantidad <= 0) {
            throw new IllegalArgumentException("La cantidad de pares debe ser mayor a cero.");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Indica el motivo de la devolución o cambio.");
        }

        String tipo = "CAMBIO".equalsIgnoreCase(tipoOperacion) ? "CAMBIO" : "DEVOLUCION";
        String condicion = (condicionProducto != null && CONDICIONES_VALIDAS.contains(condicionProducto.toUpperCase()))
                ? condicionProducto.toUpperCase() : "BUEN_ESTADO";

        Venta venta = ventaRepo.findById(idVenta)
                .orElseThrow(() -> new IllegalArgumentException("Venta no encontrada."));
        if (!"ACTIVA".equals(venta.getEstado())) {
            throw new IllegalArgumentException("Solo se pueden registrar devoluciones sobre ventas activas.");
        }

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        // Validar que la variante pertenece a esa venta y no supera lo vendido
        int totalVendidoVariante = 0;
        BigDecimal precioUnitarioVenta = BigDecimal.ZERO;
        ProductoVariante varianteDevuelta = null;

        for (DetalleVenta dv : venta.getDetalles()) {
            if (dv.getVariante().getIdVariante().equals(idVarianteDevuelta)) {
                totalVendidoVariante += dv.getCantidad();
                precioUnitarioVenta = dv.getPrecioUnitario();
                varianteDevuelta = dv.getVariante();
            }
        }
        if (varianteDevuelta == null || totalVendidoVariante == 0) {
            throw new IllegalArgumentException("La zapatilla seleccionada no pertenece a esa venta.");
        }

        int yaDevuelto = 0;
        for (DevolucionCliente prev : devolucionRepo.findByVentaIdVentaOrderByFechaDesc(idVenta)) {
            for (DetalleDevolucion dd : prev.getDetalles()) {
                if (dd.getVariante().getIdVariante().equals(idVarianteDevuelta)) {
                    yaDevuelto += dd.getCantidad();
                }
            }
        }
        int disponible = totalVendidoVariante - yaDevuelto;
        if (cantidad > disponible) {
            throw new IllegalArgumentException(
                    "Solo quedan " + disponible + " par(es) disponibles para devolver de " + varianteDevuelta.getCodigoSku() + "."
            );
        }

        InventarioProducto invDevuelta = inventarioRepo.findByVarianteIdVariante(idVarianteDevuelta)
                .orElseThrow(() -> new IllegalArgumentException("Inventario no encontrado para la zapatilla devuelta."));

        ProductoVariante varianteCambio = null;
        InventarioProducto invCambio = null;

        if ("CAMBIO".equals(tipo)) {
            if (idVarianteCambio == null) {
                throw new IllegalArgumentException("Selecciona la talla/color de reemplazo para realizar el cambio.");
            }
            if (idVarianteCambio.equals(idVarianteDevuelta) && "BUEN_ESTADO".equals(condicion)) {
                throw new IllegalArgumentException("Elige una talla o color distinto al devuelto (o marca condición Defectuoso/Reparable si es reposición).");
            }
            invCambio = inventarioRepo.findByVarianteIdVariante(idVarianteCambio)
                    .orElseThrow(() -> new IllegalArgumentException("Inventario no encontrado para la zapatilla de reemplazo."));
            if (invCambio.getStockActual() < cantidad) {
                throw new IllegalArgumentException(
                        "Stock insuficiente para el reemplazo " + invCambio.getVariante().getCodigoSku()
                        + " (Disponible: " + invCambio.getStockActual() + " pares)."
                );
            }
            varianteCambio = invCambio.getVariante();
        }

        boolean reingresaStock = "BUEN_ESTADO".equals(condicion);
        BigDecimal montoDevuelto = "DEVOLUCION".equals(tipo)
                ? precioUnitarioVenta.multiply(BigDecimal.valueOf(cantidad))
                : BigDecimal.ZERO;

        DevolucionCliente dev = new DevolucionCliente();
        dev.setVenta(venta);
        dev.setUsuario(usuario);
        dev.setCodigo(generarCodigo());
        dev.setTipoOperacion(tipo);
        dev.setMotivo(motivo.trim());
        dev.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        dev.setMontoDevuelto(montoDevuelto);
        dev.setEstado("REGISTRADA");

        DetalleDevolucion det = new DetalleDevolucion();
        det.setVariante(varianteDevuelta);
        det.setVarianteCambio(varianteCambio);
        det.setCantidad(cantidad);
        det.setPrecioUnitario(precioUnitarioVenta);
        det.setCondicionProducto(condicion);
        det.setReingresoStock(reingresaStock);
        det.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        dev.agregarDetalle(det);

        dev = devolucionRepo.save(dev);

        // 1. Reingreso al stock si volvió en buen estado
        if (reingresaStock) {
            int ant = invDevuelta.getStockActual();
            int nvo = ant + cantidad;
            invDevuelta.setStockActual(nvo);
            invDevuelta.setFechaActualizacion(LocalDateTime.now());
            inventarioRepo.save(invDevuelta);

            MovimientoProducto movIn = new MovimientoProducto();
            movIn.setVariante(varianteDevuelta);
            movIn.setUsuario(usuario);
            movIn.setTipoMovimiento("ENTRADA_DEVOLUCION");
            movIn.setCantidad(cantidad);
            movIn.setStockAnterior(ant);
            movIn.setStockNuevo(nvo);
            movIn.setMotivo(("CAMBIO".equals(tipo) ? "Cambio " : "Devolución ") + dev.getCodigo() + " (" + venta.getCodigo() + ")");
            movIn.setTipoReference("DEVOLUCION");
            movIn.setIdReferencia(dev.getIdDevolucion());
            movimientoRepo.save(movIn);
        }

        // 2. Descuento de stock del reemplazo si es CAMBIO
        if ("CAMBIO".equals(tipo) && invCambio != null) {
            int ant = invCambio.getStockActual();
            int nvo = ant - cantidad;
            invCambio.setStockActual(nvo);
            invCambio.setFechaActualizacion(LocalDateTime.now());
            inventarioRepo.save(invCambio);

            MovimientoProducto movOut = new MovimientoProducto();
            movOut.setVariante(varianteCambio);
            movOut.setUsuario(usuario);
            movOut.setTipoMovimiento("SALIDA_CAMBIO");
            movOut.setCantidad(cantidad);
            movOut.setStockAnterior(ant);
            movOut.setStockNuevo(nvo);
            movOut.setMotivo("Entrega por cambio " + dev.getCodigo() + " (" + venta.getCodigo() + ")");
            movOut.setTipoReference("DEVOLUCION");
            movOut.setIdReferencia(dev.getIdDevolucion());
            movimientoRepo.save(movOut);
        }

        // 3. Ajuste del total / saldo de la venta si es DEVOLUCION
        if ("DEVOLUCION".equals(tipo) && ajustarSaldoVenta && montoDevuelto.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal nuevoTotal = venta.getTotal().subtract(montoDevuelto).max(BigDecimal.ZERO);
            venta.setSubtotal(nuevoTotal);
            venta.setTotal(nuevoTotal);

            BigDecimal saldo = venta.getSaldoPendiente();
            if (saldo.compareTo(BigDecimal.ZERO) <= 0) {
                venta.setEstadoPago("PAGADO");
            } else if (venta.getTotalPagado().compareTo(BigDecimal.ZERO) > 0) {
                venta.setEstadoPago("PARCIAL");
            } else {
                venta.setEstadoPago("PENDIENTE");
            }
            ventaRepo.save(venta);
        }
    }

    private String generarCodigo() {
        long num = devolucionRepo.count() + 1;
        String codigo = String.format("DEV-%04d", num);
        while (devolucionRepo.existsByCodigo(codigo)) {
            num++;
            codigo = String.format("DEV-%04d", num);
        }
        return codigo;
    }

    public record LineaVentaDto(
            Integer idVariante,
            String sku,
            String descripcion,
            int cantidadVendida,
            int yaDevuelta,
            int disponibleDevolver,
            BigDecimal precioUnitario
    ) {}

    public record VentaOpcionDto(
            Integer idVenta,
            String codigo,
            String cliente,
            String fecha,
            BigDecimal total,
            BigDecimal saldoPendiente,
            List<LineaVentaDto> lineas
    ) {}
}