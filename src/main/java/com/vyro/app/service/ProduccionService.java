package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class ProduccionService {

    private final OrdenProduccionRepository ordenRepo;
    private final DetalleOrdenProduccionRepository detalleOpRepo;
    private final RequerimientoMaterialOpRepository requerimientoRepo;
    private final LoteProduccionRepository loteRepo;
    private final ConsumoMaterialLoteRepository consumoRepo;
    private final LoteEtapaRepository loteEtapaRepo;
    private final EtapaProduccionRepository etapaRepo;
    private final ControlCalidadRepository controlRepo;
    private final TipoDefectoRepository tipoDefectoRepo;
    private final PedidoRepository pedidoRepo;
    private final ProductoVarianteRepository varianteRepo;
    private final InventarioMaterialRepository inventarioMaterialRepo;
    private final UsuarioRepository usuarioRepo;
    private final FichaTecnicaService fichaService;
    private final MaterialService materialService;
    private final CatalogoService catalogoService;

    public ProduccionService(OrdenProduccionRepository ordenRepo,
                             DetalleOrdenProduccionRepository detalleOpRepo,
                             RequerimientoMaterialOpRepository requerimientoRepo,
                             LoteProduccionRepository loteRepo,
                             ConsumoMaterialLoteRepository consumoRepo,
                             LoteEtapaRepository loteEtapaRepo,
                             EtapaProduccionRepository etapaRepo,
                             ControlCalidadRepository controlRepo,
                             TipoDefectoRepository tipoDefectoRepo,
                             PedidoRepository pedidoRepo,
                             ProductoVarianteRepository varianteRepo,
                             InventarioMaterialRepository inventarioMaterialRepo,
                             UsuarioRepository usuarioRepo,
                             FichaTecnicaService fichaService,
                             MaterialService materialService,
                             CatalogoService catalogoService) {
        this.ordenRepo = ordenRepo;
        this.detalleOpRepo = detalleOpRepo;
        this.requerimientoRepo = requerimientoRepo;
        this.loteRepo = loteRepo;
        this.consumoRepo = consumoRepo;
        this.loteEtapaRepo = loteEtapaRepo;
        this.etapaRepo = etapaRepo;
        this.controlRepo = controlRepo;
        this.tipoDefectoRepo = tipoDefectoRepo;
        this.pedidoRepo = pedidoRepo;
        this.varianteRepo = varianteRepo;
        this.inventarioMaterialRepo = inventarioMaterialRepo;
        this.usuarioRepo = usuarioRepo;
        this.fichaService = fichaService;
        this.materialService = materialService;
        this.catalogoService = catalogoService;
    }

    public List<OrdenProduccion> listarOrdenes() {
        return ordenRepo.findAllByOrderByFechaCreacionDesc();
    }

    public List<LoteProduccion> listarLotes() {
        return loteRepo.findAllByOrderByIdLoteDesc();
    }

    public List<LoteProduccion> listarLotesEnCalidad() {
        return loteRepo.findByEstadoOrderByIdLoteDesc("CONTROL_CALIDAD");
    }

    public List<ControlCalidad> listarControles() {
        return controlRepo.findTop30ByOrderByFechaDesc();
    }

    public List<TipoDefecto> listarTiposDefecto() {
        return tipoDefectoRepo.findByEstadoTrueOrderByNombreAsc();
    }

    public List<EtapaProduccion> listarEtapas() {
        return etapaRepo.findByEstadoTrueOrderByOrdenAsc();
    }

    public CapProducion calcularCapacidadActual(DetalleOrdenProduccion detalle) {
        int sinLote = detalle.getParesSinLote();
        if (sinLote <= 0) {
            return new CapProducion(0, null);
        }

        int maxPares = sinLote;
        String limitante = null;

        for (DetalleFichaTecnica df : detalle.getFicha().getDetalles()) {
            BigDecimal disponible = obtenerStockMaterial(df.getMaterial().getIdMaterial());
            int posibles = disponible.divide(df.getCantidadPorPar(), 0, RoundingMode.FLOOR).intValue();
            if (posibles < maxPares) {
                maxPares = posibles;
                limitante = df.getMaterial().getNombre();
            }
        }
        return new CapProducion(Math.max(maxPares, 0), limitante);
    }

    @Transactional
    public void crearOrdenManual(Integer idVariante, Integer cantidad, String observacion, String nombreUsuario) {
        if (cantidad == null || cantidad <= 0) {
            throw new IllegalArgumentException("La cantidad de pares a producir debe ser mayor a cero.");
        }

        ProductoVariante variante = varianteRepo.findById(idVariante)
                .orElseThrow(() -> new IllegalArgumentException("Variante de zapatilla no encontrada."));
        FichaTecnica ficha = fichaService.buscarActivaPorModelo(variante.getModelo().getIdModelo())
                .orElseThrow(() -> new IllegalArgumentException(
                        "El modelo " + variante.getModelo().getNombre()
                        + " no tiene una ficha técnica activa. Créala primero en Fichas Técnicas."));
        Usuario usuario = buscarUsuario(nombreUsuario);

        OrdenProduccion op = new OrdenProduccion();
        op.setUsuario(usuario);
        op.setCodigo(generarCodigoOrden());
        op.setEstado("PENDIENTE");
        op.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : "Fabricación para stock");

        DetalleOrdenProduccion det = new DetalleOrdenProduccion();
        det.setOrdenProduccion(op);
        det.setVariante(variante);
        det.setFicha(ficha);
        det.setCantidadSolicitada(cantidad);
        det.setCantidadProducida(0);
        det.setCantidadPendiente(cantidad);
        det.setEstado("PENDIENTE");

        op.getDetalles().add(det);
        op = ordenRepo.save(op);

        for (DetalleOrdenProduccion d : op.getDetalles()) {
            recalcularRequerimientosDetalle(d);
        }
    }

    @Transactional
    public void crearOrdenDesdePedido(Integer idPedido, String observacion, String nombreUsuario) {
        Pedido pedido = pedidoRepo.findById(idPedido)
                .orElseThrow(() -> new IllegalArgumentException("Pedido no encontrado."));
        if (pedido.getDetalles() == null || pedido.getDetalles().isEmpty()) {
            throw new IllegalArgumentException("El pedido no tiene productos cargados.");
        }

        Usuario usuario = buscarUsuario(nombreUsuario);

        OrdenProduccion op = new OrdenProduccion();
        op.setPedido(pedido);
        op.setUsuario(usuario);
        op.setCodigo(generarCodigoOrden());
        op.setEstado("PENDIENTE");
        op.setObservacion(observacion != null && !observacion.isBlank()
                ? observacion.trim()
                : "Generada desde pedido " + pedido.getCodigo());

        for (DetallePedido dp : pedido.getDetalles()) {
            FichaTecnica ficha = fichaService.buscarActivaPorModelo(dp.getVariante().getModelo().getIdModelo())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "El modelo " + dp.getVariante().getModelo().getNombre()
                            + " del pedido " + pedido.getCodigo()
                            + " no tiene ficha técnica activa. Créala primero en Fichas Técnicas."));

            DetalleOrdenProduccion det = new DetalleOrdenProduccion();
            det.setOrdenProduccion(op);
            det.setVariante(dp.getVariante());
            det.setFicha(ficha);
            det.setCantidadSolicitada(dp.getCantidad());
            det.setCantidadProducida(0);
            det.setCantidadPendiente(dp.getCantidad());
            det.setEstado("PENDIENTE");
            op.getDetalles().add(det);
        }

        op = ordenRepo.save(op);

        for (DetalleOrdenProduccion d : op.getDetalles()) {
            recalcularRequerimientosDetalle(d);
        }

        if ("PENDIENTE".equals(pedido.getEstado()) || "CONFIRMADO".equals(pedido.getEstado())) {
            pedido.setEstado("EN_PRODUCCION");
            pedidoRepo.save(pedido);
        }
    }

    @Transactional
    public void recalcularRequerimientos(Integer idDetalleOp) {
        DetalleOrdenProduccion detalle = detalleOpRepo.findById(idDetalleOp)
                .orElseThrow(() -> new IllegalArgumentException("Línea de producción no encontrada."));
        recalcularRequerimientosDetalle(detalle);
    }

    @Transactional
    public void crearLoteParcial(Integer idDetalleOp, Integer cantidadLote, String observacion, String nombreUsuario) {
        if (cantidadLote == null || cantidadLote <= 0) {
            throw new IllegalArgumentException("La cantidad del lote debe ser mayor a cero.");
        }

        DetalleOrdenProduccion detalle = detalleOpRepo.findById(idDetalleOp)
                .orElseThrow(() -> new IllegalArgumentException("Línea de producción no encontrada."));

        int disponiblesParaLote = detalle.getParesSinLote();
        if (disponiblesParaLote <= 0) {
            throw new IllegalArgumentException("Esta línea ya tiene todos sus pares programados o terminados.");
        }
        if (cantidadLote > disponiblesParaLote) {
            throw new IllegalArgumentException("Solo faltan " + disponiblesParaLote + " pares por programar en esta línea.");
        }

        CapProducion cap = calcularCapacidadActual(detalle);
        if (cantidadLote > cap.maxPares()) {
            throw new IllegalArgumentException(
                    "Stock insuficiente para " + cantidadLote + " pares. Con tu almacén actual puedes lanzar hasta "
                    + cap.maxPares() + " pares (limita: " + cap.materialLimitante() + ")."
            );
        }

        Usuario usuario = buscarUsuario(nombreUsuario);
        EtapaProduccion primeraEtapa = etapaRepo.findByEstadoTrueOrderByOrdenAsc().stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No hay etapas de producción configuradas."));

        // 1. Crear el lote
        LoteProduccion lote = new LoteProduccion();
        lote.setDetalleOp(detalle);
        lote.setCodigo(generarCodigoLote());
        lote.setCantidadProgramada(cantidadLote);
        lote.setCantidadIniciada(cantidadLote);
        lote.setCantidadTerminada(0);
        lote.setFechaInicio(LocalDateTime.now());
        lote.setEstado("EN_PRODUCCION");
        lote = loteRepo.save(lote);

        // 2. Descontar materiales del almacén y registrar consumo planificado/real del lote
        BigDecimal paresBd = BigDecimal.valueOf(cantidadLote);
        for (DetalleFichaTecnica df : detalle.getFicha().getDetalles()) {
            BigDecimal requerido = df.getCantidadPorPar().multiply(paresBd);

            materialService.registrarMovimiento(
                    df.getMaterial().getIdMaterial(),
                    "SALIDA_PRODUCCION",
                    requerido,
                    "Consumo " + lote.getCodigo() + " (" + cantidadLote + " pares " + detalle.getVariante().getCodigoSku() + ")",
                    "PRODUCCION",
                    lote.getIdLote(),
                    nombreUsuario
            );

            ConsumoMaterialLote consumo = new ConsumoMaterialLote();
            consumo.setLote(lote);
            consumo.setMaterial(df.getMaterial());
            consumo.setCantidadPlanificada(requerido);
            consumo.setCantidadReal(requerido);
            consumo.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : "Consumo automático por ficha técnica");
            consumoRepo.save(consumo);
        }

        // 3. Iniciar etapa 1 (CORTE)
        LoteEtapa etapaInicial = new LoteEtapa();
        etapaInicial.setLote(lote);
        etapaInicial.setEtapa(primeraEtapa);
        etapaInicial.setUsuario(usuario);
        etapaInicial.setFechaInicio(LocalDateTime.now());
        etapaInicial.setEstado("EN_PROCESO");
        etapaInicial.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : "Inicio de lote");
        loteEtapaRepo.save(etapaInicial);

        // 4. Actualizar estados de detalle y orden
        detalle.setEstado("EN_PRODUCCION");
        detalleOpRepo.save(detalle);

        OrdenProduccion op = detalle.getOrdenProduccion();
        if (op.getFechaInicio() == null) {
            op.setFechaInicio(LocalDateTime.now());
        }
        op.setEstado("EN_PRODUCCION");
        ordenRepo.save(op);

        // 5. Recalcular faltantes para los pares que aún queden sin lote
        detalle.getLotes().add(lote);
        recalcularRequerimientosDetalle(detalle);
    }

    @Transactional
    public void avanzarEtapa(Integer idLote, String observacion, String nombreUsuario) {
        LoteProduccion lote = loteRepo.findById(idLote)
                .orElseThrow(() -> new IllegalArgumentException("Lote no encontrado."));
        if (!"EN_PRODUCCION".equals(lote.getEstado())) {
            throw new IllegalArgumentException("Este lote ya no puede avanzar etapas manuales (estado actual: " + lote.getEstado() + ").");
        }

        Usuario usuario = buscarUsuario(nombreUsuario);
        LoteEtapa actual = loteEtapaRepo
                .findFirstByLoteIdLoteAndEstadoOrderByIdLoteEtapaDesc(idLote, "EN_PROCESO")
                .orElseThrow(() -> new IllegalArgumentException("No se encontró una etapa en proceso para este lote."));

        int ordenActual = actual.getEtapa().getOrden();
        if (ordenActual >= 6) {
            throw new IllegalArgumentException("El lote ya está en Control de Calidad; regístralo en la pestaña Control de Calidad.");
        }

        List<EtapaProduccion> etapas = etapaRepo.findByEstadoTrueOrderByOrdenAsc();
        EtapaProduccion siguiente = etapas.stream()
                .filter(e -> e.getOrden() > ordenActual)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No existe una siguiente etapa configurada."));

        // Cerrar etapa actual
        actual.setEstado("TERMINADO");
        actual.setFechaFin(LocalDateTime.now());
        if (observacion != null && !observacion.isBlank()) {
            actual.setObservacion(observacion.trim());
        }
        loteEtapaRepo.save(actual);

        // Abrir siguiente etapa
        LoteEtapa nueva = new LoteEtapa();
        nueva.setLote(lote);
        nueva.setEtapa(siguiente);
        nueva.setUsuario(usuario);
        nueva.setFechaInicio(LocalDateTime.now());
        nueva.setEstado("EN_PROCESO");
        nueva.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        loteEtapaRepo.save(nueva);

        if ("CONTROL_CALIDAD".equals(siguiente.getNombre()) || siguiente.getOrden() == 6) {
            lote.setEstado("CONTROL_CALIDAD");
            loteRepo.save(lote);
        }
    }

    @Transactional
    public void registrarControlCalidad(Integer idLote, Integer aprobados, Integer reparables,
                                        Integer defectuosos, Integer idTipoDefecto,
                                        String observacion, String nombreUsuario) {
        LoteProduccion lote = loteRepo.findById(idLote)
                .orElseThrow(() -> new IllegalArgumentException("Lote no encontrado."));
        if (!"CONTROL_CALIDAD".equals(lote.getEstado())) {
            throw new IllegalArgumentException("El lote debe estar en etapa de Control de Calidad para ser inspeccionado.");
        }

        int ap = aprobados != null ? aprobados : 0;
        int rep = reparables != null ? reparables : 0;
        int def = defectuosos != null ? defectuosos : 0;
        if (ap < 0 || rep < 0 || def < 0) {
            throw new IllegalArgumentException("Las cantidades de calidad no pueden ser negativas.");
        }

        int revisados = ap + rep + def;
        if (revisados != lote.getCantidadProgramada()) {
            throw new IllegalArgumentException(
                    "La suma de Aprobados + Reparables + Defectuosos (" + revisados
                    + ") debe ser igual a los pares del lote (" + lote.getCantidadProgramada() + ")."
            );
        }

        Usuario usuario = buscarUsuario(nombreUsuario);

        ControlCalidad control = new ControlCalidad();
        control.setLote(lote);
        control.setUsuario(usuario);
        control.setCantidadRevisada(revisados);
        control.setCantidadAprobada(ap);
        control.setCantidadReparable(rep);
        control.setCantidadDefectuosa(def);
        control.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);

        int noAprobados = rep + def;
        if (noAprobados > 0 && idTipoDefecto != null) {
            TipoDefecto tipoDefecto = tipoDefectoRepo.findById(idTipoDefecto)
                    .orElseThrow(() -> new IllegalArgumentException("Tipo de defecto no encontrado."));
            DetalleDefecto dd = new DetalleDefecto();
            dd.setControl(control);
            dd.setTipoDefecto(tipoDefecto);
            dd.setCantidad(noAprobados);
            dd.setObservacion(control.getObservacion());
            control.getDefectos().add(dd);
        }
        controlRepo.save(control);

        // Cerrar etapa CONTROL_CALIDAD y registrar TERMINADO
        loteEtapaRepo.findFirstByLoteIdLoteAndEstadoOrderByIdLoteEtapaDesc(idLote, "EN_PROCESO")
                .ifPresent(et -> {
                    et.setEstado("TERMINADO");
                    et.setFechaFin(LocalDateTime.now());
                    loteEtapaRepo.save(et);
                });

        etapaRepo.findByEstadoTrueOrderByOrdenAsc().stream()
                .filter(e -> "TERMINADO".equals(e.getNombre()) || e.getOrden() == 7)
                .findFirst()
                .ifPresent(etTerminado -> {
                    LoteEtapa cierre = new LoteEtapa();
                    cierre.setLote(lote);
                    cierre.setEtapa(etTerminado);
                    cierre.setUsuario(usuario);
                    cierre.setFechaInicio(LocalDateTime.now());
                    cierre.setFechaFin(LocalDateTime.now());
                    cierre.setEstado("TERMINADO");
                    cierre.setObservacion("Aprobados: " + ap + " | Reparables: " + rep + " | Defectuosos: " + def);
                    loteEtapaRepo.save(cierre);
                });

        // Finalizar lote
        lote.setCantidadTerminada(ap);
        lote.setFechaFin(LocalDateTime.now());
        lote.setEstado("TERMINADO");
        loteRepo.save(lote);

        // Ingresar SOLO los pares aprobados al stock de productos terminados
        DetalleOrdenProduccion detalle = lote.getDetalleOp();
        if (ap > 0) {
            catalogoService.registrarMovimiento(
                    detalle.getVariante().getIdVariante(),
                    "ENTRADA_PRODUCCION",
                    ap,
                    "Control de calidad aprobado — " + lote.getCodigo() + " (" + detalle.getOrdenProduccion().getCodigo() + ")",
                    nombreUsuario
            );
        }

        // Actualizar avance de la orden de producción
        int nuevaProducida = detalle.getCantidadProducida() + ap;
        int nuevaPendiente = Math.max(detalle.getCantidadSolicitada() - nuevaProducida, 0);
        detalle.setCantidadProducida(nuevaProducida);
        detalle.setCantidadPendiente(nuevaPendiente);
        detalle.setEstado(nuevaPendiente == 0 ? "COMPLETADA" : "EN_PRODUCCION");
        detalleOpRepo.save(detalle);

        recalcularRequerimientosDetalle(detalle);

        OrdenProduccion op = detalle.getOrdenProduccion();
        boolean todaOrdenCompleta = op.getDetalles().stream()
                .allMatch(d -> d.getCantidadPendiente() == 0);
        if (todaOrdenCompleta) {
            op.setEstado("COMPLETADA");
            op.setFechaFin(LocalDateTime.now());
            ordenRepo.save(op);

            if (op.getPedido() != null && "EN_PRODUCCION".equals(op.getPedido().getEstado())) {
                Pedido pedido = op.getPedido();
                pedido.setEstado("LISTO");
                pedidoRepo.save(pedido);
            }
        }
    }

    private void recalcularRequerimientosDetalle(DetalleOrdenProduccion detalle) {
        requerimientoRepo.deleteByDetalleOpIdDetalleOp(detalle.getIdDetalleOp());
        requerimientoRepo.flush();

        int paresPendientesProgramar = detalle.getParesSinLote();
        if (paresPendientesProgramar <= 0) {
            return;
        }

        BigDecimal paresBd = BigDecimal.valueOf(paresPendientesProgramar);
        for (DetalleFichaTecnica df : detalle.getFicha().getDetalles()) {
            BigDecimal requerido = df.getCantidadPorPar().multiply(paresBd);
            BigDecimal disponible = obtenerStockMaterial(df.getMaterial().getIdMaterial());
            BigDecimal faltante = requerido.subtract(disponible);
            if (faltante.compareTo(BigDecimal.ZERO) < 0) {
                faltante = BigDecimal.ZERO;
            }

            RequerimientoMaterialOp req = new RequerimientoMaterialOp();
            req.setDetalleOp(detalle);
            req.setMaterial(df.getMaterial());
            req.setCantidadRequerida(requerido);
            req.setCantidadDisponible(disponible);
            req.setCantidadFaltante(faltante);
            req.setFechaCalculo(LocalDateTime.now());
            requerimientoRepo.save(req);
        }
    }

    private BigDecimal obtenerStockMaterial(Integer idMaterial) {
        return inventarioMaterialRepo.findByMaterialIdMaterial(idMaterial)
                .map(InventarioMaterial::getStockActual)
                .orElse(BigDecimal.ZERO);
    }

    private Usuario buscarUsuario(String nombreUsuario) {
        return usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));
    }

    private String generarCodigoOrden() {
        int siguiente = ordenRepo.findTopByOrderByIdOrdenProduccionDesc()
                .map(o -> o.getIdOrdenProduccion() + 1)
                .orElse(1);
        return String.format("OP-%04d", siguiente);
    }

    private String generarCodigoLote() {
        int siguiente = loteRepo.findTopByOrderByIdLoteDesc()
                .map(l -> l.getIdLote() + 1)
                .orElse(1);
        return String.format("LOT-%04d", siguiente);
    }

    public record CapProducion(int maxPares, String materialLimitante) {}
}