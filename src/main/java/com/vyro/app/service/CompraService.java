package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.util.CostoPromedioCalculator;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class CompraService {

    private static final Set<String> ESTADOS_MANUALES = Set.of("SOLICITADA", "APROBADA", "PEDIDA", "CANCELADA");

    private final OrdenCompraRepository ordenRepo;
    private final DetalleOrdenCompraRepository detalleRepo;
    private final RecepcionCompraRepository recepcionRepo;
    private final ProveedorRepository proveedorRepo;
    private final MaterialRepository materialRepo;
    private final InventarioMaterialRepository inventarioMaterialRepo;
    private final UsuarioRepository usuarioRepo;
    private final MaterialService materialService;
    private final EntityManager entityManager;

    public CompraService(OrdenCompraRepository ordenRepo,
                         DetalleOrdenCompraRepository detalleRepo,
                         RecepcionCompraRepository recepcionRepo,
                         ProveedorRepository proveedorRepo,
                         MaterialRepository materialRepo,
                         InventarioMaterialRepository inventarioMaterialRepo,
                         UsuarioRepository usuarioRepo,
                         MaterialService materialService,
                         EntityManager entityManager) {
        this.ordenRepo = ordenRepo;
        this.detalleRepo = detalleRepo;
        this.recepcionRepo = recepcionRepo;
        this.proveedorRepo = proveedorRepo;
        this.materialRepo = materialRepo;
        this.inventarioMaterialRepo = inventarioMaterialRepo;
        this.usuarioRepo = usuarioRepo;
        this.materialService = materialService;
        this.entityManager = entityManager;
    }

    public List<OrdenCompra> listarOrdenes() {
        return ordenRepo.findAllByOrderByFechaOrdenDesc();
    }

    public Optional<OrdenCompra> buscarPorId(Integer id) {
        return ordenRepo.findById(id);
    }

    public List<RecepcionCompra> listarUltimasRecepciones() {
        return recepcionRepo.findTop25ByOrderByFechaRecepcionDesc();
    }

    @Transactional
    public void crearOrdenCompra(Integer idProveedor, LocalDate fechaEstimada, String observacion,
                                 List<Integer> materialIds, List<BigDecimal> cantidades,
                                 List<BigDecimal> precios, String nombreUsuario) {
        if (materialIds == null || materialIds.isEmpty()) {
            throw new IllegalArgumentException("Agrega al menos un material a la orden de compra.");
        }

        Proveedor proveedor = proveedorRepo.findById(idProveedor)
                .orElseThrow(() -> new IllegalArgumentException("Proveedor no encontrado."));
        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        OrdenCompra orden = new OrdenCompra();
        orden.setProveedor(proveedor);
        orden.setUsuario(usuario);
        orden.setCodigo(generarCodigoOrden());
        orden.setFechaEstimada(fechaEstimada);
        orden.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        orden.setEstado("SOLICITADA");

        BigDecimal total = BigDecimal.ZERO;
        Set<Integer> materialesAgregados = new HashSet<>();

        for (int i = 0; i < materialIds.size(); i++) {
            Integer idMat = materialIds.get(i);
            BigDecimal cant = cantidades.get(i);
            BigDecimal precio = precios.get(i);

            if (idMat == null || cant == null || cant.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Todas las cantidades solicitadas deben ser mayores a cero.");
            }
            if (precio == null || precio.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("El precio unitario no puede ser negativo.");
            }
            if (!materialesAgregados.add(idMat)) {
                throw new IllegalArgumentException("No repitas el mismo material en dos filas; suma la cantidad en una sola línea.");
            }

            Material material = materialRepo.findById(idMat)
                    .orElseThrow(() -> new IllegalArgumentException("Material no encontrado."));

            BigDecimal subtotalLinea = cant.multiply(precio).setScale(2, RoundingMode.HALF_UP);

            DetalleOrdenCompra det = new DetalleOrdenCompra();
            det.setOrdenCompra(orden);
            det.setMaterial(material);
            det.setCantidadSolicitada(cant);
            det.setCantidadRecibida(BigDecimal.ZERO);
            det.setPrecioUnitario(precio);
            det.setSubtotal(subtotalLinea);

            orden.getDetalles().add(det);
            total = total.add(subtotalLinea);
        }

        orden.setSubtotal(total);
        orden.setTotal(total);
        ordenRepo.save(orden);
    }

    @Transactional
    public void cambiarEstadoManual(Integer idOrdenCompra, String nuevoEstado) {
        OrdenCompra orden = ordenRepo.findByIdForUpdate(idOrdenCompra)
                .orElseThrow(() -> new IllegalArgumentException("Orden de compra no encontrada."));
        String estadoLimpio = nuevoEstado.trim().toUpperCase();

        if (!ESTADOS_MANUALES.contains(estadoLimpio)) {
            throw new IllegalArgumentException("Estado no permitido de forma manual.");
        }
        if ("RECIBIDA".equals(orden.getEstado())) {
            throw new IllegalArgumentException("Una orden ya recibida por completo no puede cambiar de estado.");
        }
        if ("CANCELADA".equals(estadoLimpio) && orden.isTieneRecepciones()) {
            throw new IllegalArgumentException("No se puede cancelar una orden que ya tiene materiales recibidos en almacén.");
        }

        orden.setEstado(estadoLimpio);
        ordenRepo.save(orden);
    }

    @Transactional
    public void registrarRecepcion(Integer idOrdenCompra, String numeroDocumento, String observacion,
                                   List<Integer> detalleIds, List<String> cantidadesTexto,
                                   String nombreUsuario) {
        OrdenCompra orden = ordenRepo.findByIdForUpdate(idOrdenCompra)
                .orElseThrow(() -> new IllegalArgumentException("Orden de compra no encontrada."));

        if (!orden.isPuedeRecibir()) {
            throw new IllegalArgumentException("Esta orden ya está " + orden.getEstadoLegible().toLowerCase() + ".");
        }
        if (detalleIds == null || detalleIds.isEmpty()) {
            throw new IllegalArgumentException("No se enviaron líneas para recibir.");
        }
        java.util.Set<Integer> idsUnicos = new java.util.HashSet<>(detalleIds);
        if (idsUnicos.size() != detalleIds.size()) {
            throw new IllegalArgumentException("La recepción contiene líneas duplicadas.");
        }

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        RecepcionCompra recepcion = new RecepcionCompra();
        recepcion.setOrdenCompra(orden);
        recepcion.setUsuario(usuario);
        recepcion.setNumeroDocumento(numeroDocumento != null && !numeroDocumento.isBlank() ? numeroDocumento.trim() : null);
        recepcion.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);

        int lineasRecibidas = 0;

        // Cargar líneas una sola vez y ordenar en memoria (material, detalle) para orden determinista.
        Map<Integer, DetalleOrdenCompra> detallesPorId = new HashMap<>();
        for (DetalleOrdenCompra d : detalleRepo.findAllById(detalleIds)) {
            detallesPorId.put(d.getIdDetalleCompra(), d);
        }
        for (Integer idDet : detalleIds) {
            DetalleOrdenCompra d = detallesPorId.get(idDet);
            if (d == null) {
                throw new IllegalArgumentException("Línea de compra no encontrada.");
            }
            if (!d.getOrdenCompra().getIdOrdenCompra().equals(idOrdenCompra)) {
                throw new IllegalArgumentException("La línea no corresponde a esta orden de compra.");
            }
        }

        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < detalleIds.size(); i++) indices.add(i);
        indices.sort((a, b) -> {
            DetalleOrdenCompra da = detallesPorId.get(detalleIds.get(a));
            DetalleOrdenCompra db = detallesPorId.get(detalleIds.get(b));
            int cmp = Integer.compare(da.getMaterial().getIdMaterial(), db.getMaterial().getIdMaterial());
            return cmp != 0 ? cmp : Integer.compare(da.getIdDetalleCompra(), db.getIdDetalleCompra());
        });

        for (int idx : indices) {
            String valorTexto = (cantidadesTexto != null && idx < cantidadesTexto.size()) ? cantidadesTexto.get(idx) : "";
            BigDecimal cantRecibir = parseCantidad(valorTexto);

            if (cantRecibir.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            if (cantRecibir.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("Las cantidades recibidas no pueden ser negativas.");
            }

            DetalleOrdenCompra detalle = detallesPorId.get(detalleIds.get(idx));

            BigDecimal pendiente = detalle.getCantidadPendiente();
            if (cantRecibir.compareTo(pendiente) > 0) {
                throw new IllegalArgumentException(
                        "Para " + detalle.getMaterial().getNombre() + " intentas recibir "
                        + cantRecibir.stripTrailingZeros().toPlainString()
                        + ", pero solo faltan " + pendiente.stripTrailingZeros().toPlainString() + "."
                );
            }

            // 1. Recalcular costo promedio ponderado antes de sumar al stock
            actualizarCostoPromedio(detalle.getMaterial(), cantRecibir, detalle.getPrecioUnitario());

            // 2. Sumar al inventario y registrar el movimiento ENTRADA_COMPRA
            String motivo = "Recepción " + orden.getCodigo()
                    + (recepcion.getNumeroDocumento() != null ? " (Doc: " + recepcion.getNumeroDocumento() + ")" : "");
            materialService.registrarMovimiento(
                    detalle.getMaterial().getIdMaterial(),
                    "ENTRADA_COMPRA",
                    cantRecibir,
                    motivo,
                    "COMPRA",
                    orden.getIdOrdenCompra(),
                    nombreUsuario,
                    detalle.getPrecioUnitario()
            );

            // 3. Actualizar acumulado recibido en la línea
            detalle.setCantidadRecibida(detalle.getCantidadRecibida().add(cantRecibir));
            detalleRepo.save(detalle);

            // 4. Guardar detalle de esta recepción
            DetalleRecepcion detRec = new DetalleRecepcion();
            detRec.setRecepcion(recepcion);
            detRec.setDetalleCompra(detalle);
            detRec.setCantidadRecibida(cantRecibir);
            recepcion.getDetalles().add(detRec);

            lineasRecibidas++;
        }

        if (lineasRecibidas == 0) {
            throw new IllegalArgumentException("Ingresa al menos una cantidad mayor a cero para registrar la recepción.");
        }

        recepcionRepo.save(recepcion);

        boolean todoCompleto = orden.getDetalles().stream()
                .allMatch(d -> d.getCantidadPendiente().compareTo(BigDecimal.ZERO) == 0);
        orden.setEstado(todoCompleto ? "RECIBIDA" : "RECIBIDA_PARCIAL");
        ordenRepo.save(orden);
    }

    private void actualizarCostoPromedio(Material material, BigDecimal cantEntrada, BigDecimal precioCompra) {
        if (precioCompra == null || precioCompra.compareTo(BigDecimal.ZERO) <= 0) {
            // Regla vigente: una recepción con precio cero no recalcula costo promedio.
            return;
        }
        // Bloquea material e inventario en la misma transacción para evitar promedio ponderado stale.
        Material materialBloqueado = materialRepo.findByIdForUpdate(material.getIdMaterial())
                .orElseThrow(() -> new IllegalArgumentException("Material no encontrado."));
        // Refresca por si la entidad ya estaba en el contexto de persistencia (evita costo stale).
        entityManager.refresh(materialBloqueado, LockModeType.PESSIMISTIC_WRITE);

        InventarioMaterial inv = inventarioMaterialRepo.findByMaterialIdMaterialForUpdate(material.getIdMaterial())
                .orElse(null);
        if (inv != null) {
            entityManager.refresh(inv, LockModeType.PESSIMISTIC_WRITE);
        }
        BigDecimal stockAnterior = (inv != null && inv.getStockActual() != null) ? inv.getStockActual() : BigDecimal.ZERO;
        BigDecimal costoAnterior = materialBloqueado.getCostoPromedio() != null
                ? materialBloqueado.getCostoPromedio() : BigDecimal.ZERO;

        BigDecimal nuevoCosto = CostoPromedioCalculator.calcular(
                stockAnterior, costoAnterior, cantEntrada, precioCompra);
        materialBloqueado.setCostoPromedio(nuevoCosto);
        materialRepo.save(materialBloqueado);
    }

    private BigDecimal parseCantidad(String texto) {
        if (texto == null || texto.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(texto.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Cantidad no válida: " + texto);
        }
    }

    private String generarCodigoOrden() {
        int siguiente = ordenRepo.findTopByOrderByIdOrdenCompraDesc()
                .map(o -> o.getIdOrdenCompra() + 1)
                .orElse(1);
        return String.format("OC-%04d", siguiente);
    }
}