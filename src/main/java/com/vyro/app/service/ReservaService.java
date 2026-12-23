package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Centraliza las reservas de producto terminado y la cola de pedidos por
 * atender. Una reserva separa disponibilidad pero no descuenta stock físico;
 * el descuento se realiza recién al entregar o vender.
 */
@Service
public class ReservaService {

    public static final String ATENCION_LISTO = "LISTO_PARA_ENTREGA";
    public static final String ATENCION_PARCIAL = "RESERVA_PARCIAL";
    public static final String ATENCION_PRODUCCION = "EN_PRODUCCION";
    public static final String ATENCION_FALTA_FICHA = "FALTA_FICHA_TECNICA";
    public static final String ATENCION_PENDIENTE = "PENDIENTE_PRODUCCION";
    public static final String ATENCION_ENTREGADO = "ENTREGADO";
    public static final String ATENCION_CANCELADO = "CANCELADO";

    private final ReservaStockProductoRepository reservaRepo;
    private final InventarioProductoRepository inventarioRepo;
    private final OrdenProduccionRepository ordenRepo;
    private final FichaTecnicaRepository fichaRepo;
    private final PedidoRepository pedidoRepo;
    private final EntityManager entityManager;
    private final TransactionTemplate requiresNewTx;

    public ReservaService(ReservaStockProductoRepository reservaRepo,
                          InventarioProductoRepository inventarioRepo,
                          OrdenProduccionRepository ordenRepo,
                          FichaTecnicaRepository fichaRepo,
                          PedidoRepository pedidoRepo,
                          EntityManager entityManager,
                          PlatformTransactionManager transactionManager) {
        this.reservaRepo = reservaRepo;
        this.inventarioRepo = inventarioRepo;
        this.ordenRepo = ordenRepo;
        this.fichaRepo = fichaRepo;
        this.pedidoRepo = pedidoRepo;
        this.entityManager = entityManager;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Ajusta las reservas activas de un pedido con el stock fisico actual.
     * Si ya existia una reserva para la linea, se actualiza la misma fila para
     * no duplicar disponibilidad. Nunca reserva por encima del stock libre.
     *
     * Orden de bloqueos: PEDIDO (for update) -> INVENTARIO (for update, por
     * id de variante ascendente). Esto evita interbloqueos con entrega/cancelacion
     * que bloquean pedido y luego inventario.
     */
    @Transactional
    public int reservarPedido(Pedido pedido) {
        if (pedido == null || pedido.getIdPedido() == null) {
            return 0;
        }

        Pedido pedidoActual = pedidoRepo.findByIdForUpdate(pedido.getIdPedido()).orElse(null);
        if (pedidoActual != null) {
            entityManager.refresh(pedidoActual, LockModeType.PESSIMISTIC_WRITE);
        }
        if (pedidoActual == null || pedidoActual.getDetalles() == null
                || "ENTREGADO".equals(pedidoActual.getEstado())
                || "CANCELADO".equals(pedidoActual.getEstado())) {
            return 0;
        }

        List<DetallePedido> detalles = new ArrayList<>(pedidoActual.getDetalles());
        detalles.sort(Comparator.comparing(
                (DetallePedido d) -> d.getVariante() != null ? d.getVariante().getIdVariante() : Integer.MAX_VALUE,
                Comparator.nullsLast(Integer::compareTo)));

        int totalReservado = 0;
        for (DetallePedido detalle : detalles) {
            if (detalle == null || detalle.getVariante() == null || detalle.getVariante().getIdVariante() == null) {
                continue;
            }
            Integer idVariante = detalle.getVariante().getIdVariante();
            Optional<InventarioProducto> inventario = inventarioRepo.findByVarianteIdVarianteForUpdate(idVariante);
            int stock = inventario.map(InventarioProducto::getStockActual).orElse(0);

            List<ReservaStockProducto> activasDetalle = reservaRepo
                    .findByDetallePedidoIdDetallePedidoAndEstadoOrderByIdReservaAsc(
                            detalle.getIdDetallePedido(), ReservaStockProducto.ESTADO_ACTIVA);
            ReservaStockProducto existente = activasDetalle.isEmpty() ? null : activasDetalle.get(0);
            // Defensa ante duplicados historicos: consolidar en una sola reserva activa.
            if (activasDetalle.size() > 1) {
                int acumulada = 0;
                for (ReservaStockProducto r : activasDetalle) {
                    acumulada += Math.max(r.getCantidad() != null ? r.getCantidad() : 0, 0);
                }
                existente.setCantidad(acumulada);
                for (int i = 1; i < activasDetalle.size(); i++) {
                    liberarReserva(activasDetalle.get(i), "Reserva activa duplicada consolidada automaticamente");
                }
            }

            int reservadoActual = existente != null && existente.getCantidad() != null ? existente.getCantidad() : 0;
            int totalActivoVariante = Optional.ofNullable(
                    reservaRepo.sumCantidadActivaPorVariante(idVariante)).orElse(0);
            int reservadoOtros = Math.max(totalActivoVariante - reservadoActual, 0);
            int libre = Math.max(stock - reservadoOtros, 0);
            int nuevaCantidad = Math.min(detalle.getCantidad(), libre);

            if (nuevaCantidad > 0) {
                ReservaStockProducto reserva = existente != null ? existente : new ReservaStockProducto();
                if (reserva.getIdReserva() == null) {
                    reserva.setDetallePedido(detalle);
                    reserva.setVariante(detalle.getVariante());
                    reserva.setEstado(ReservaStockProducto.ESTADO_ACTIVA);
                    reserva.setFechaCreacion(LocalDateTime.now());
                }
                reserva.setCantidad(nuevaCantidad);
                reserva.setFechaActualizacion(LocalDateTime.now());
                reservaRepo.save(reserva);
                totalReservado += nuevaCantidad;
            } else if (existente != null) {
                liberarReserva(existente, "Sin stock libre para mantener la reserva");
            }
        }

        actualizarEstadoAtencion(pedidoActual);
        return totalReservado;
    }

    /**
     * Renueva reservas de todos los pedidos aun no entregados.
     * Cada pedido se procesa en una transaccion independiente para no mantener
     * bloqueos largos ni una tx gigante. Si ya existe una tx activa (p.ej. tests
     * @Transactional), procesa en la tx actual para poder ver cambios no commiteados.
     */
    public int renovarReservasPendientes() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return renovarReservasPendientesEnTxActual();
        }
        List<Integer> ids = pedidoRepo.findByEstadoNotInOrderByFechaPedidoAsc(
                        List.of("ENTREGADO", "CANCELADO"))
                .stream().map(Pedido::getIdPedido).filter(Objects::nonNull).toList();
        int total = 0;
        for (Integer pedidoId : ids) {
            try {
                Integer r = requiresNewTx.execute(status -> {
                    Pedido p = pedidoRepo.findById(pedidoId).orElse(null);
                    return p == null ? 0 : reservarPedido(p);
                });
                total += (r != null ? r : 0);
            } catch (Exception e) {
                // Error aislado por pedido: se registra y se continua con los demas.
                org.slf4j.LoggerFactory.getLogger(ReservaService.class)
                        .error("Error renovando reservas del pedido {} (aislado, se continua)", pedidoId, e);
            }
        }
        return total;
    }

    private int renovarReservasPendientesEnTxActual() {
        List<Pedido> pedidos = pedidoRepo.findByEstadoNotInOrderByFechaPedidoAsc(
                List.of("ENTREGADO", "CANCELADO"));
        int total = 0;
        for (Pedido pedido : pedidos) {
            if (pedido == null || pedido.getIdPedido() == null) continue;
            total += reservarPedido(pedido);
        }
        return total;
    }

    /**
     * Variante explicita para llamadas que requieren tx independiente por pedido.
     * (El listener AFTER_COMMIT usa el outbox processor; este metodo queda
     * disponible para compatibilidad/manual.)
     */
    public int renovarReservasPendientesNuevaTx() {
        return renovarReservasPendientes();
    }

    @Transactional(readOnly = true)
    public boolean pedidoCubierto(Integer idPedido) {
        Pedido pedido = pedidoRepo.findById(idPedido).orElse(null);
        if (pedido == null || pedido.getDetalles().isEmpty()) {
            return false;
        }
        List<ReservaStockProducto> activas = reservaRepo
                .findByDetallePedidoPedidoIdPedidoAndEstadoOrderByIdReservaAsc(
                        idPedido, ReservaStockProducto.ESTADO_ACTIVA);
        Map<Integer, Integer> reservadoPorDetalle = new HashMap<>();
        for (ReservaStockProducto reserva : activas) {
            reservadoPorDetalle.merge(reserva.getDetallePedido().getIdDetallePedido(),
                    reserva.getCantidad(), Integer::sum);
        }
        return pedido.getDetalles().stream()
                .allMatch(det -> reservadoPorDetalle.getOrDefault(det.getIdDetallePedido(), 0) >= det.getCantidad());
    }

    @Transactional
    public void liberarPedido(Integer idPedido, String motivo) {
        Pedido pedido = pedidoRepo.findByIdForUpdate(idPedido).orElse(null);
        if (pedido == null) return;
        entityManager.refresh(pedido, LockModeType.PESSIMISTIC_WRITE);
        if ("ENTREGADO".equals(pedido.getEstado())) {
            throw new IllegalArgumentException("No se puede liberar reservas de un pedido ya entregado.");
        }
        List<ReservaStockProducto> activas = reservaRepo
                .findByDetallePedidoPedidoIdPedidoAndEstadoOrderByIdReservaAsc(
                        idPedido, ReservaStockProducto.ESTADO_ACTIVA);
        if (activas.isEmpty() && (ATENCION_CANCELADO.equals(pedido.getEstadoAtencion()) || "CANCELADO".equals(pedido.getEstado()))) {
            if (!ATENCION_CANCELADO.equals(pedido.getEstadoAtencion())) {
                pedido.setEstadoAtencion(ATENCION_CANCELADO);
                pedidoRepo.save(pedido);
            }
            return; // ya liberado
        }
        for (ReservaStockProducto reserva : activas) {
            liberarReserva(reserva, motivo);
        }
        // No revivir un pedido que ya cambio de estado por otra transaccion.
        if (!"ENTREGADO".equals(pedido.getEstado())) {
            pedido.setEstadoAtencion(ATENCION_CANCELADO);
            pedidoRepo.save(pedido);
        }
    }

    @Transactional
    public void consumirPedido(Integer idPedido, String motivo) {
        Pedido pedido = pedidoRepo.findByIdForUpdate(idPedido).orElse(null);
        if (pedido == null) return;
        entityManager.refresh(pedido, LockModeType.PESSIMISTIC_WRITE);
        if ("CANCELADO".equals(pedido.getEstado())) {
            throw new IllegalArgumentException("No se puede consumir reservas de un pedido cancelado.");
        }
        List<ReservaStockProducto> activas = reservaRepo
                .findByDetallePedidoPedidoIdPedidoAndEstadoOrderByIdReservaAsc(
                        idPedido, ReservaStockProducto.ESTADO_ACTIVA);
        if (activas.isEmpty() && (ATENCION_ENTREGADO.equals(pedido.getEstadoAtencion()) || "ENTREGADO".equals(pedido.getEstado()))) {
            if (!ATENCION_ENTREGADO.equals(pedido.getEstadoAtencion())) {
                pedido.setEstadoAtencion(ATENCION_ENTREGADO);
                pedidoRepo.save(pedido);
            }
            return; // ya consumido
        }
        LocalDateTime ahora = LocalDateTime.now();
        for (ReservaStockProducto reserva : activas) {
            reserva.setEstado(ReservaStockProducto.ESTADO_CONSUMIDA);
            reserva.setFechaActualizacion(ahora);
            reserva.setFechaLiberacion(ahora);
            reserva.setMotivoLiberacion(motivo != null ? motivo : "Consumida al entregar el pedido");
            reservaRepo.save(reserva);
        }
        if (!"CANCELADO".equals(pedido.getEstado())) {
            pedido.setEstadoAtencion(ATENCION_ENTREGADO);
            pedidoRepo.save(pedido);
        }
    }

    @Transactional(readOnly = true)
    public int reservadoActivoDetalle(Integer idDetallePedido) {
        return Optional.ofNullable(reservaRepo.sumCantidadActivaPorDetalle(idDetallePedido)).orElse(0);
    }

    /**
     * Cantidad reservada activa de una variante que pertenece a pedidos
     * distintos del indicado. Para una venta independiente se pasa null y se
     * obtiene la reserva total, de modo que nunca se pueda consumir stock ya
     * separado para otro pedido.
     */
    @Transactional(readOnly = true)
    public int reservadoActivoDeOtros(Integer idVariante, Integer idPedido) {
        return Optional.ofNullable(
                        reservaRepo.sumCantidadActivaPorVarianteExcluyendoPedido(idVariante, idPedido))
                .orElse(0);
    }

    @Transactional(readOnly = true)
    public Map<Integer, Integer> reservadoActivoPorDetalle(Integer idPedido) {
        List<ReservaStockProducto> activas = reservaRepo
                .findByDetallePedidoPedidoIdPedidoAndEstadoOrderByIdReservaAsc(
                        idPedido, ReservaStockProducto.ESTADO_ACTIVA);
        Map<Integer, Integer> resultado = new HashMap<>();
        for (ReservaStockProducto reserva : activas) {
            resultado.merge(reserva.getDetallePedido().getIdDetallePedido(),
                    reserva.getCantidad(), Integer::sum);
        }
        return resultado;
    }

    /**
     * Construye la cola completa de pedidos por atender. Hace consultas
     * agregadas de stock, reservas y órdenes para evitar N+1 al renderizar
     * /produccion.
     */
    @Transactional
    public List<PedidoAtencion> listarPedidosPorAtender() {
        Map<Integer, Integer> stock = new HashMap<>();
        for (InventarioProducto inv : inventarioRepo.findAll()) {
            stock.put(inv.getVariante().getIdVariante(), inv.getStockActual());
        }

        Map<Integer, Integer> reservadoTotal = new HashMap<>();
        for (Object[] fila : reservaRepo.sumCantidadActivaAgrupadaPorVariante()) {
            reservadoTotal.put(((Number) fila[0]).intValue(), ((Number) fila[1]).intValue());
        }

        Map<Integer, Map<Integer, Integer>> enProduccionPorPedido = new HashMap<>();
        Map<Integer, List<String>> ordenesActivas = new HashMap<>();
        List<OrdenProduccion> ordenes = ordenRepo.findByEstadoNotInOrderByFechaCreacionDesc(
                List.of("COMPLETADA", "CANCELADA"));
        for (OrdenProduccion orden : ordenes) {
            if (orden.getPedido() != null) {
                Integer idPedido = orden.getPedido().getIdPedido();
                ordenesActivas.computeIfAbsent(idPedido, k -> new ArrayList<>())
                        .add(orden.getCodigo());
                for (DetalleOrdenProduccion det : orden.getDetalles()) {
                    enProduccionPorPedido
                            .computeIfAbsent(idPedido, k -> new HashMap<>())
                            .merge(det.getVariante().getIdVariante(),
                                    Math.max(det.getCantidadPendiente(), 0), Integer::sum);
                }
            }
        }

        Set<Integer> modelosConFicha = new HashSet<>(fichaRepo.findModelosConFichaActiva());

        // Una sola consulta de reservas activas para todos los pedidos de la
        // cola. Antes se consultaba una vez por pedido (N+1).
        Map<Integer, Map<Integer, Integer>> reservasPorPedido = new HashMap<>();
        for (ReservaStockProducto reserva : reservaRepo.findByEstadoOrderByIdReservaAsc(
                ReservaStockProducto.ESTADO_ACTIVA)) {
            if (reserva.getDetallePedido() == null || reserva.getDetallePedido().getPedido() == null) {
                continue;
            }
            reservasPorPedido
                    .computeIfAbsent(reserva.getDetallePedido().getPedido().getIdPedido(), k -> new HashMap<>())
                    .merge(reserva.getDetallePedido().getIdDetallePedido(), reserva.getCantidad(), Integer::sum);
        }

        List<Pedido> pedidos = pedidoRepo.findByEstadoNotInOrderByFechaPedidoAsc(
                List.of("ENTREGADO", "CANCELADO"));

        List<PedidoAtencion> resultado = new ArrayList<>();
        for (Pedido pedido : pedidos) {
            List<PedidoAtencion> uno = construirAtencion(pedido, stock, reservadoTotal,
                    enProduccionPorPedido, ordenesActivas, modelosConFicha, reservasPorPedido);
            if (!uno.isEmpty()) {
                resultado.add(uno.get(0));
            }
        }
        return resultado;
    }

    /**
     * Recalcula y persiste el estado de atencion de un pedido.
     */
    @Transactional
    public void actualizarEstadoAtencion(Pedido pedido) {
        if (pedido == null || pedido.getIdPedido() == null) return;
        Pedido actual = pedidoRepo.findByIdForUpdate(pedido.getIdPedido()).orElse(null);
        if (actual == null) return;
        entityManager.refresh(actual, LockModeType.PESSIMISTIC_WRITE);
        if ("ENTREGADO".equals(actual.getEstado())) {
            if (!ATENCION_ENTREGADO.equals(actual.getEstadoAtencion())) {
                actual.setEstadoAtencion(ATENCION_ENTREGADO);
                pedidoRepo.save(actual);
            }
            return;
        }
        if ("CANCELADO".equals(actual.getEstado())) {
            if (!ATENCION_CANCELADO.equals(actual.getEstadoAtencion())) {
                actual.setEstadoAtencion(ATENCION_CANCELADO);
                pedidoRepo.save(actual);
            }
            return;
        }

        Map<Integer, Integer> stock = new HashMap<>();
        for (InventarioProducto inv : inventarioRepo.findAll()) {
            stock.put(inv.getVariante().getIdVariante(), inv.getStockActual());
        }
        Map<Integer, Integer> reservadoTotal = new HashMap<>();
        for (Object[] fila : reservaRepo.sumCantidadActivaAgrupadaPorVariante()) {
            reservadoTotal.put(((Number) fila[0]).intValue(), ((Number) fila[1]).intValue());
        }
        Map<Integer, Integer> enProduccion = new HashMap<>();
        Map<Integer, List<String>> ordenesActivas = new HashMap<>();
        List<OrdenProduccion> ordenes = ordenRepo.findByPedidoIdPedidoAndEstadoNotInOrderByFechaCreacionDesc(
                actual.getIdPedido(), List.of("COMPLETADA", "CANCELADA"));
        for (OrdenProduccion orden : ordenes) {
            ordenesActivas.computeIfAbsent(actual.getIdPedido(), k -> new ArrayList<>()).add(orden.getCodigo());
            for (DetalleOrdenProduccion det : orden.getDetalles()) {
                enProduccion.merge(det.getVariante().getIdVariante(),
                        Math.max(det.getCantidadPendiente(), 0), Integer::sum);
            }
        }
        Set<Integer> modelosConFicha = new HashSet<>(fichaRepo.findModelosConFichaActiva());

        List<PedidoAtencion> atenciones = construirAtencion(actual, stock, reservadoTotal,
                Map.of(actual.getIdPedido(), enProduccion), ordenesActivas, modelosConFicha, null);
        if (!atenciones.isEmpty()) {
            PedidoAtencion atencion = atenciones.get(0);
            boolean cambio = false;
            if (!"ENTREGADO".equals(actual.getEstado()) && !"CANCELADO".equals(actual.getEstado())) {
                if (!Objects.equals(actual.getEstadoAtencion(), atencion.estadoAtencion())) {
                    actual.setEstadoAtencion(atencion.estadoAtencion());
                    cambio = true;
                }
                // Promover a LISTO cuando la reserva cubre todo el pedido.
                if (ATENCION_LISTO.equals(atencion.estadoAtencion())
                        && ("PENDIENTE".equals(actual.getEstado()) || "CONFIRMADO".equals(actual.getEstado())
                            || "EN_PRODUCCION".equals(actual.getEstado()))) {
                    actual.setEstado("LISTO");
                    cambio = true;
                }
            }
            if (cambio) {
                pedidoRepo.save(actual);
            }
        }
    }

    private List<PedidoAtencion> construirAtencion(Pedido pedido,
                                                    Map<Integer, Integer> stock,
                                                    Map<Integer, Integer> reservadoTotal,
                                                    Map<Integer, Map<Integer, Integer>> enProduccionPorPedido,
                                                    Map<Integer, List<String>> ordenesActivas,
                                                    Set<Integer> modelosConFicha,
                                                    Map<Integer, Map<Integer, Integer>> reservasPorPedido) {
        if (pedido.getDetalles() == null || pedido.getDetalles().isEmpty()) {
            return List.of();
        }

        // La producción de un pedido no cubre a otro pedido del mismo SKU.
        Map<Integer, Integer> enProduccion = enProduccionPorPedido != null
                ? enProduccionPorPedido.getOrDefault(pedido.getIdPedido(), Map.of())
                : Map.of();

        Map<Integer, Integer> reservadoPorDetalle = reservasPorPedido != null
                ? new HashMap<>(reservasPorPedido.getOrDefault(pedido.getIdPedido(), Map.of()))
                : new HashMap<>();
        if (reservasPorPedido == null) {
            for (ReservaStockProducto reserva : reservaRepo
                    .findByDetallePedidoPedidoIdPedidoAndEstadoOrderByIdReservaAsc(
                            pedido.getIdPedido(), ReservaStockProducto.ESTADO_ACTIVA)) {
                reservadoPorDetalle.merge(reserva.getDetallePedido().getIdDetallePedido(),
                        reserva.getCantidad(), Integer::sum);
            }
        }

        int totalPares = 0;
        int totalReservado = 0;
        int totalEnProduccion = 0;
        int totalPorProducir = 0;
        boolean faltaFicha = false;
        boolean todoReservado = true;

        List<LineaAtencion> lineas = new ArrayList<>();
        for (DetallePedido detalle : pedido.getDetalles()) {
            ProductoVariante variante = detalle.getVariante();
            Integer idVariante = variante.getIdVariante();
            int reservadoLinea = reservadoPorDetalle.getOrDefault(detalle.getIdDetallePedido(), 0);
            int stockFisico = stock.getOrDefault(idVariante, 0);
            int reservadoVariante = reservadoTotal.getOrDefault(idVariante, 0);
            int enProd = enProduccion.getOrDefault(idVariante, 0);
            int disponible = Math.max(stockFisico - reservadoVariante, 0);
            int porProducir = Math.max(detalle.getCantidad() - reservadoLinea - enProd, 0);
            boolean lineaFaltaFicha = variante.getModelo() == null
                    || !modelosConFicha.contains(variante.getModelo().getIdModelo());
            String estado = reservadoLinea >= detalle.getCantidad()
                    ? "RESERVADO"
                    : (enProd > 0 ? "EN_PRODUCCION" : (lineaFaltaFicha ? "FALTA_FICHA" : "POR_PRODUCIR"));

            totalPares += detalle.getCantidad();
            totalReservado += reservadoLinea;
            totalEnProduccion += enProd;
            totalPorProducir += porProducir;
            faltaFicha |= lineaFaltaFicha;
            todoReservado &= reservadoLinea >= detalle.getCantidad();

            lineas.add(new LineaAtencion(
                    detalle.getIdDetallePedido(),
                    variante.getCodigoSku(),
                    variante.getModelo() != null ? variante.getModelo().getNombre() : "Sin modelo",
                    variante.getTalla() != null ? variante.getTalla().getNombre() : "",
                    variante.getColor() != null ? variante.getColor().getNombre() : "",
                    detalle.getCantidad(),
                    stockFisico,
                    reservadoLinea,
                    reservadoVariante,
                    disponible,
                    enProd,
                    porProducir,
                    lineaFaltaFicha,
                    estado
            ));
        }

        List<String> ordenes = ordenesActivas.getOrDefault(pedido.getIdPedido(), List.of());
        String estadoAtencion;
        if (todoReservado) {
            estadoAtencion = ATENCION_LISTO;
        } else if (faltaFicha) {
            estadoAtencion = ATENCION_FALTA_FICHA;
        } else if (totalEnProduccion > 0) {
            estadoAtencion = ATENCION_PRODUCCION;
        } else if (totalReservado > 0) {
            estadoAtencion = ATENCION_PARCIAL;
        } else {
            estadoAtencion = ATENCION_PENDIENTE;
        }

        boolean puedeGenerar = !todoReservado && !faltaFicha
                && totalPorProducir > 0 && ordenes.isEmpty();
        String motivo;
        if (todoReservado) {
            motivo = "Pedido cubierto por stock reservado. Listo para entregar.";
        } else if (faltaFicha) {
            motivo = "Falta ficha técnica activa para uno o más modelos.";
        } else if (!ordenes.isEmpty()) {
            motivo = "Ya existe una orden activa: " + String.join(", ", ordenes) + ".";
        } else if (totalPorProducir > 0) {
            motivo = "Faltan " + totalPorProducir + " pares por producir.";
        } else {
            motivo = "Sin pares pendientes de producir.";
        }

        String ordenesTexto = ordenes.isEmpty() ? "" : String.join(", ", ordenes);
        PedidoAtencion atencion = new PedidoAtencion(
                pedido.getIdPedido(),
                pedido.getCodigo(),
                pedido.getCliente() != null ? pedido.getCliente().getNombreRazonSocial() : "",
                pedido.getFechaEntregaEstimada(),
                pedido.getEstado(),
                estadoAtencion,
                totalPares,
                totalReservado,
                totalEnProduccion,
                totalPorProducir,
                faltaFicha,
                puedeGenerar,
                motivo,
                ordenesTexto,
                lineas
        );
        return List.of(atencion);
    }

    private void liberarReserva(ReservaStockProducto reserva, String motivo) {
        reserva.setEstado(ReservaStockProducto.ESTADO_LIBERADA);
        reserva.setFechaActualizacion(LocalDateTime.now());
        reserva.setFechaLiberacion(LocalDateTime.now());
        reserva.setMotivoLiberacion(motivo);
        reservaRepo.save(reserva);
    }

    public record LineaAtencion(
            Integer idDetallePedido,
            String sku,
            String modelo,
            String talla,
            String color,
            int cantidad,
            int stockFisico,
            int reservado,
            int reservadoTotal,
            int disponible,
            int enProduccion,
            int porProducir,
            boolean faltaFicha,
            String estado
    ) {
        public boolean isReservada() {
            return reservado >= cantidad;
        }
    }

    public record PedidoAtencion(
            Integer idPedido,
            String codigo,
            String cliente,
            java.time.LocalDate fechaEntregaEstimada,
            String estadoPedido,
            String estadoAtencion,
            int totalPares,
            int totalReservado,
            int totalEnProduccion,
            int totalPorProducir,
            boolean faltaFichaTecnica,
            boolean puedeGenerarOrden,
            String motivo,
            String ordenesActivas,
            List<LineaAtencion> lineas
    ) {
        public boolean isPuedeEntregar() {
            return ATENCION_LISTO.equals(estadoAtencion)
                    && !ATENCION_ENTREGADO.equals(estadoAtencion)
                    && !ATENCION_CANCELADO.equals(estadoAtencion);
        }

        public String getEstadoAtencionTexto() {
            return switch (estadoAtencion) {
                case ATENCION_LISTO -> "Listo para entregar";
                case ATENCION_PARCIAL -> "Reserva parcial";
                case ATENCION_PRODUCCION -> "En producción";
                case ATENCION_FALTA_FICHA -> "Falta ficha técnica";
                case ATENCION_ENTREGADO -> "Entregado";
                case ATENCION_CANCELADO -> "Cancelado";
                default -> "Pendiente de producción";
            };
        }

        public String getBadgeClass() {
            return switch (estadoAtencion) {
                case ATENCION_LISTO -> "bg-success";
                case ATENCION_PARCIAL -> "bg-info text-dark";
                case ATENCION_PRODUCCION -> "bg-warning text-dark";
                case ATENCION_FALTA_FICHA -> "bg-danger";
                case ATENCION_ENTREGADO -> "bg-secondary";
                case ATENCION_CANCELADO -> "bg-dark";
                default -> "bg-secondary";
            };
        }
    }
}
