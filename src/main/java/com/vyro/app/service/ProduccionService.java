package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.util.CalculadoraConsumo;
import com.vyro.app.util.ResultadoConfirmacionConsumo;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
    private final ReservaService reservaService;
    private final EntityManager entityManager;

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
                             CatalogoService catalogoService,
                             ReservaService reservaService,
                             EntityManager entityManager) {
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
        this.reservaService = reservaService;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<OrdenProduccion> listarOrdenes() {
        List<OrdenProduccion> ordenes = ordenRepo.findAllByOrderByFechaCreacionDesc();
        ordenes.forEach(this::inicializarOrden);
        return ordenes;
    }

    @Transactional(readOnly = true)
    public List<LoteProduccion> listarLotes() {
        List<LoteProduccion> lotes = loteRepo.findAllByOrderByIdLoteDesc();
        lotes.forEach(this::inicializarLote);
        return lotes;
    }

    @Transactional(readOnly = true)
    public List<LoteProduccion> listarLotesEnCalidad() {
        List<LoteProduccion> lotes = loteRepo.findByEstadoOrderByIdLoteDesc("CONTROL_CALIDAD");
        lotes.forEach(this::inicializarLote);
        return lotes;
    }

    @Transactional(readOnly = true)
    public List<ControlCalidad> listarControles() {
        List<ControlCalidad> controles = controlRepo.findTop30ByOrderByFechaDesc();
        controles.forEach(this::inicializarControl);
        return controles;
    }

    public List<TipoDefecto> listarTiposDefecto() {
        return tipoDefectoRepo.findByEstadoTrueOrderByNombreAsc();
    }

    public List<EtapaProduccion> listarEtapas() {
        return etapaRepo.findByEstadoTrueOrderByOrdenAsc();
    }

    public CapacidadProduccion calcularCapacidadActual(DetalleOrdenProduccion detalle) {
        int sinLote = detalle.getParesSinLote();
        if (sinLote <= 0) {
            return new CapacidadProduccion(0, 0, null);
        }

        int maxPares = sinLote;
        int maxDocenas = sinLote / 12;
        String limitante = null;
        Talla talla = detalle.getVariante() != null ? detalle.getVariante().getTalla() : null;

        for (DetalleFichaTecnica df : detalle.getFicha().getDetalles()) {
            BigDecimal disponible = obtenerStockMaterial(df.getMaterial().getIdMaterial());
            int posibles = paresPosibles(disponible, df, talla);
            int docenas = docenasPosibles(disponible, df, talla);
            if (posibles < maxPares) {
                maxPares = posibles;
                limitante = df.getMaterial().getNombre();
            }
            if (docenas < maxDocenas) {
                maxDocenas = docenas;
            }
        }
        return new CapacidadProduccion(Math.max(maxPares, 0), Math.max(maxDocenas, 0), limitante);
    }

    private int paresPosibles(BigDecimal disponible, DetalleFichaTecnica df, Talla talla) {
        if (talla != null && df.tieneConsumoTalla(talla)) {
            BigDecimal porPar = df.getConsumoPorPar(talla);
            if (porPar.compareTo(BigDecimal.ZERO) <= 0) return 0;
            return disponible.divide(porPar, 0, java.math.RoundingMode.FLOOR).intValue();
        }
        return CalculadoraConsumo.paresMaximos(disponible, df.getCantidadOriginal(), df.getBaseConsumo());
    }

    private int docenasPosibles(BigDecimal disponible, DetalleFichaTecnica df, Talla talla) {
        if (talla != null && df.tieneConsumoTalla(talla)) {
            BigDecimal porPar = df.getConsumoPorPar(talla);
            if (porPar.compareTo(BigDecimal.ZERO) <= 0) return 0;
            BigDecimal porDocena = porPar
                    .multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                    .setScale(CalculadoraConsumo.ESCALA_CANTIDAD, java.math.RoundingMode.HALF_UP);
            return disponible.divide(porDocena, 0, java.math.RoundingMode.FLOOR).intValue();
        }
        return CalculadoraConsumo.docenasCompletas(disponible, df.getCantidadOriginal(), df.getBaseConsumo());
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
        if ("ENTREGADO".equals(pedido.getEstado()) || "CANCELADO".equals(pedido.getEstado())) {
            throw new IllegalArgumentException("No se puede producir un pedido ya entregado o cancelado.");
        }

        List<OrdenProduccion> activas = ordenRepo
                .findByPedidoIdPedidoAndEstadoNotInOrderByFechaCreacionDesc(
                        idPedido, List.of("COMPLETADA", "CANCELADA"));
        if (!activas.isEmpty()) {
            throw new IllegalArgumentException(
                    "Este pedido ya tiene una orden de producción activa: "
                    + activas.get(0).getCodigo() + ". Termínala antes de generar otra.");
        }

        // Reservar primero evita producir pares que ya están en stock.
        reservaService.reservarPedido(pedido);
        Map<Integer, Integer> reservadoPorDetalle = reservaService.reservadoActivoPorDetalle(idPedido);

        // Agrupar faltantes por variante para no crear líneas duplicadas cuando
        // el pedido repite la misma talla/color en varias líneas.
        Map<Integer, Integer> faltantesPorVariante = new LinkedHashMap<>();
        Map<Integer, DetallePedido> referenciaPorVariante = new LinkedHashMap<>();
        for (DetallePedido dp : pedido.getDetalles()) {
            int reservado = reservadoPorDetalle.getOrDefault(dp.getIdDetallePedido(), 0);
            int faltante = Math.max(dp.getCantidad() - reservado, 0);
            if (faltante > 0) {
                faltantesPorVariante.merge(dp.getVariante().getIdVariante(), faltante, Integer::sum);
                referenciaPorVariante.putIfAbsent(dp.getVariante().getIdVariante(), dp);
            }
        }

        if (faltantesPorVariante.isEmpty()) {
            reservaService.actualizarEstadoAtencion(pedido);
            throw new IllegalArgumentException(
                    "El pedido ya está cubierto por stock reservado; no hay pares faltantes para producir.");
        }

        Usuario usuario = buscarUsuario(nombreUsuario);
        OrdenProduccion op = new OrdenProduccion();
        op.setPedido(pedido);
        op.setUsuario(usuario);
        op.setCodigo(generarCodigoOrden());
        op.setEstado("PENDIENTE");
        op.setObservacion(observacion != null && !observacion.isBlank()
                ? observacion.trim()
                : "Generada solo por faltantes del pedido " + pedido.getCodigo());

        // La ficha técnica se exige únicamente para las variantes que realmente
        // necesitan fabricación, no para registrar el pedido.
        for (Map.Entry<Integer, Integer> faltante : faltantesPorVariante.entrySet()) {
            DetallePedido referencia = referenciaPorVariante.get(faltante.getKey());
            ProductoVariante variante = referencia.getVariante();
            FichaTecnica ficha = fichaService.buscarActivaPorModelo(variante.getModelo().getIdModelo())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "El modelo " + variante.getModelo().getNombre()
                            + " del pedido " + pedido.getCodigo()
                            + " no tiene ficha técnica activa. Créala primero en Fichas Técnicas."));

            DetalleOrdenProduccion det = new DetalleOrdenProduccion();
            det.setOrdenProduccion(op);
            det.setVariante(variante);
            det.setFicha(ficha);
            det.setCantidadSolicitada(faltante.getValue());
            det.setCantidadProducida(0);
            det.setCantidadPendiente(faltante.getValue());
            det.setEstado("PENDIENTE");
            op.getDetalles().add(det);
        }

        op = ordenRepo.save(op);
        for (DetalleOrdenProduccion d : op.getDetalles()) {
            recalcularRequerimientosDetalle(d);
        }

        if ("PENDIENTE".equals(pedido.getEstado()) || "CONFIRMADO".equals(pedido.getEstado())
                || "LISTO".equals(pedido.getEstado())) {
            pedido.setEstado("EN_PRODUCCION");
            pedidoRepo.save(pedido);
        }
        reservaService.actualizarEstadoAtencion(pedido);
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

        CapacidadProduccion cap = calcularCapacidadActual(detalle);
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

        // 1. Crear el lote con copia de los costos de la ficha.
        LoteProduccion lote = new LoteProduccion();
        lote.setDetalleOp(detalle);
        lote.setCodigo(generarCodigoLote());
        lote.setCantidadProgramada(cantidadLote);
        lote.setCantidadIniciada(cantidadLote);
        lote.setCantidadTerminada(0);
        lote.setFechaInicio(LocalDateTime.now());
        lote.setEstado("EN_PRODUCCION");
        lote.setCostoManoObraPorPar(detalle.getFicha().getCostoManoObraPorPar());
        lote.setOtrosGastosPorPar(detalle.getFicha().getOtrosGastosPorPar());
        lote = loteRepo.save(lote);

        // 2. Entregar materiales al taller. Solo se descuenta lo entregado;
        //    el consumo real queda pendiente hasta que el responsable lo confirme.
        Talla talla = detalle.getVariante() != null ? detalle.getVariante().getTalla() : null;
        for (DetalleFichaTecnica df : detalle.getFicha().getDetalles()) {
            BigDecimal requerido = df.getConsumoRequeridoPorTalla(cantidadLote, talla);
            BigDecimal costoUnitario = df.getMaterial().getCostoPromedio() != null
                    ? df.getMaterial().getCostoPromedio()
                    : BigDecimal.ZERO;

            materialService.registrarMovimiento(
                    df.getMaterial().getIdMaterial(),
                    "SALIDA_PRODUCCION",
                    requerido,
                    "Entrega para lote " + lote.getCodigo() + " (" + cantidadLote + " pares "
                            + detalle.getVariante().getCodigoSku() + ")",
                    "PRODUCCION",
                    lote.getIdLote(),
                    nombreUsuario,
                    costoUnitario
            );

            ConsumoMaterialLote consumo = new ConsumoMaterialLote();
            consumo.setLote(lote);
            consumo.setMaterial(df.getMaterial());
            consumo.setCantidadPlanificada(requerido);
            consumo.setCantidadEntregada(requerido);
            consumo.setCantidadReal(null);
            consumo.setCantidadDevuelta(BigDecimal.ZERO);
            consumo.setMerma(BigDecimal.ZERO);
            consumo.setCostoUnitario(costoUnitario);
            consumo.setCostoTotal(requerido.multiply(costoUnitario)
                    .setScale(2, java.math.RoundingMode.HALF_UP));
            consumo.setEstado("PLANIFICADO");
            consumo.setConfirmadoManual(false);
            consumo.setOrigenDatos("REGISTRADO");
            consumo.setObservacion(observacion != null && !observacion.isBlank()
                    ? observacion.trim()
                    : "Consumo planificado por ficha técnica");
            ConsumoMaterialLote guardado = consumoRepo.save(consumo);
            lote.getConsumos().add(guardado);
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
    public void confirmarConsumoReal(Integer idLote,
                                     List<Long> consumoIds,
                                     List<BigDecimal> cantidadesReales,
                                     List<BigDecimal> mermas,
                                     String observacion,
                                     String nombreUsuario) {
        LoteProduccion lote = loteRepo.findById(idLote)
                .orElseThrow(() -> new IllegalArgumentException("Lote no encontrado."));
        if ("TERMINADO".equals(lote.getEstado())) {
            throw new IllegalArgumentException("El lote ya está terminado; no se puede modificar su consumo real.");
        }
        if (consumoIds == null || consumoIds.isEmpty()) {
            throw new IllegalArgumentException("No se enviaron líneas de consumo para confirmar.");
        }
        java.util.Set<Long> idsUnicos = new java.util.HashSet<>(consumoIds);
        if (idsUnicos.size() != consumoIds.size()) {
            throw new IllegalArgumentException("La confirmación contiene líneas de consumo duplicadas.");
        }

        Usuario usuario = buscarUsuario(nombreUsuario);
        // Cargar IDs necesarios una sola vez y ordenar en memoria (material, consumo) para orden determinista.
        Map<Long, Integer> materialPorConsumo = new HashMap<>();
        Map<Long, Integer> lotePorConsumo = new HashMap<>();
        for (Object[] row : consumoRepo.findInfoByIds(consumoIds)) {
            Long id = ((Number) row[0]).longValue();
            Integer materialId = ((Number) row[1]).intValue();
            Integer loteIdConsumo = ((Number) row[2]).intValue();
            materialPorConsumo.put(id, materialId);
            lotePorConsumo.put(id, loteIdConsumo);
        }
        for (Long idConsumo : consumoIds) {
            Integer materialId = materialPorConsumo.get(idConsumo);
            Integer loteIdConsumo = lotePorConsumo.get(idConsumo);
            if (materialId == null || loteIdConsumo == null) {
                throw new IllegalArgumentException("Línea de consumo no encontrada.");
            }
            if (!loteIdConsumo.equals(idLote)) {
                throw new IllegalArgumentException("La línea de consumo no pertenece a este lote.");
            }
        }

        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < consumoIds.size(); i++) indices.add(i);
        indices.sort((a, b) -> {
            Long ca = consumoIds.get(a);
            Long cb = consumoIds.get(b);
            int cmp = Integer.compare(
                    materialPorConsumo.getOrDefault(ca, Integer.MAX_VALUE),
                    materialPorConsumo.getOrDefault(cb, Integer.MAX_VALUE));
            return cmp != 0 ? cmp : Long.compare(ca, cb);
        });

        for (int idx : indices) {
            Long idConsumo = consumoIds.get(idx);
            BigDecimal real = (cantidadesReales != null && idx < cantidadesReales.size())
                    ? cantidadesReales.get(idx) : null;
            BigDecimal merma = (mermas != null && idx < mermas.size())
                    ? mermas.get(idx) : BigDecimal.ZERO;

            if (idConsumo == null || real == null || merma == null) {
                throw new IllegalArgumentException("Completa el consumo real y la merma de todas las líneas.");
            }
            if (real.compareTo(BigDecimal.ZERO) < 0 || merma.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("El consumo real y la merma no pueden ser negativos.");
            }

            ConsumoMaterialLote consumo = consumoRepo.findByIdForUpdate(idConsumo)
                    .orElseThrow(() -> new IllegalArgumentException("Línea de consumo no encontrada."));
            if (!consumo.getLote().getIdLote().equals(idLote)) {
                throw new IllegalArgumentException("La línea de consumo no pertenece a este lote.");
            }
            if (consumo.isConfirmado()) {
                throw new IllegalArgumentException("El consumo de " + consumo.getMaterial().getNombre()
                        + " ya fue confirmado; no se descuenta dos veces.");
            }

            BigDecimal costoUnitario = consumo.getCostoUnitario() != null
                    ? consumo.getCostoUnitario() : BigDecimal.ZERO;
            ResultadoConfirmacionConsumo resultado = ResultadoConfirmacionConsumo.calcular(
                    consumo.getCantidadEntregada(), real, merma, costoUnitario);

            if (resultado.adicional().compareTo(BigDecimal.ZERO) > 0) {
                materialService.registrarMovimiento(
                        consumo.getMaterial().getIdMaterial(),
                        "SALIDA_PRODUCCION_ADICIONAL",
                        resultado.adicional(),
                        "Consumo adicional lote " + lote.getCodigo(),
                        "PRODUCCION",
                        lote.getIdLote(),
                        nombreUsuario,
                        costoUnitario
                );
            }
            if (resultado.devolucion().compareTo(BigDecimal.ZERO) > 0) {
                materialService.registrarMovimiento(
                        consumo.getMaterial().getIdMaterial(),
                        "ENTRADA_DEVOLUCION_PRODUCCION",
                        resultado.devolucion(),
                        "Devolución de sobrante lote " + lote.getCodigo(),
                        "PRODUCCION",
                        lote.getIdLote(),
                        nombreUsuario,
                        costoUnitario
                );
            }

            consumo.setCantidadReal(real.setScale(8, java.math.RoundingMode.HALF_UP));
            consumo.setMerma(merma.setScale(8, java.math.RoundingMode.HALF_UP));
            consumo.setCantidadDevuelta(resultado.devolucion());
            consumo.setCostoTotal(resultado.costoTotal());
            consumo.setEstado("CONFIRMADO");
            consumo.setFechaConfirmacion(LocalDateTime.now());
            consumo.setUsuarioConfirmacion(usuario);
            consumo.setConfirmadoManual(true);
            consumo.setOrigenDatos("REGISTRADO");
            if (observacion != null && !observacion.isBlank()) {
                consumo.setObservacion(observacion.trim());
            }
            consumoRepo.save(consumo);
        }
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
        LoteProduccion lote = loteRepo.findByIdForUpdate(idLote)
                .orElseThrow(() -> new IllegalArgumentException("Lote no encontrado."));
        if (controlRepo.existsByLoteIdLote(idLote)) {
            throw new IllegalArgumentException("Este lote ya tiene un control de calidad registrado.");
        }
        if (!"CONTROL_CALIDAD".equals(lote.getEstado())) {
            throw new IllegalArgumentException("El lote debe estar en etapa de Control de Calidad para ser inspeccionado.");
        }
        List<ConsumoMaterialLote> consumos = consumoRepo.findByLoteIdLoteOrderByIdConsumoAsc(idLote);
        boolean consumoPendiente = consumos.stream().anyMatch(c -> !c.isConfirmado());
        if (consumoPendiente) {
            throw new IllegalArgumentException(
                    "Antes de cerrar el lote confirma el consumo real de todos los materiales.");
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

        // Ingreso stock aprobado: la renovacion de reservas pendientes se programa
        // tras commit (desde CatalogoService.registrarMovimiento) para evitar
        // invertir el orden de bloqueos inventario->pedido dentro de esta transaccion.

        // Actualizar avance de la orden de produccion (bloqueado para evitar sobreconteo)
        DetalleOrdenProduccion detalleBloqueado = detalleOpRepo.findByIdForUpdate(detalle.getIdDetalleOp())
                .orElseThrow(() -> new IllegalArgumentException("Detalle de orden de produccion no encontrado."));
        entityManager.refresh(detalleBloqueado, LockModeType.PESSIMISTIC_WRITE);
        int nuevaProducida = detalleBloqueado.getCantidadProducida() + ap;
        if (nuevaProducida > detalleBloqueado.getCantidadSolicitada()) {
            throw new IllegalArgumentException(
                    "Los pares aprobados superan la cantidad pendiente de la orden de produccion.");
        }
        int nuevaPendiente = Math.max(detalleBloqueado.getCantidadSolicitada() - nuevaProducida, 0);
        detalleBloqueado.setCantidadProducida(nuevaProducida);
        detalleBloqueado.setCantidadPendiente(nuevaPendiente);
        detalleBloqueado.setEstado(nuevaPendiente == 0 ? "COMPLETADA" : "EN_PRODUCCION");
        detalleOpRepo.save(detalleBloqueado);
        detalle = detalleBloqueado;

        recalcularRequerimientosDetalle(detalle);

        OrdenProduccion op = detalle.getOrdenProduccion();
        boolean todaOrdenCompleta = op.getDetalles().stream()
                .allMatch(d -> d.getCantidadPendiente() == 0);
        if (todaOrdenCompleta) {
            op.setEstado("COMPLETADA");
            op.setFechaFin(LocalDateTime.now());
            ordenRepo.save(op);
        }

        if (op.getPedido() != null) {
            Pedido pedido = op.getPedido();
            if (todaOrdenCompleta) {
                // Si la calidad dejó faltantes, el pedido sigue en producción
                // y podrá generar una nueva orden solo por esos pares.
                pedido.setEstado(reservaService.pedidoCubierto(pedido.getIdPedido())
                        ? "LISTO" : "EN_PRODUCCION");
                pedidoRepo.save(pedido);
            }
            reservaService.actualizarEstadoAtencion(pedido);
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
        Talla talla = detalle.getVariante() != null ? detalle.getVariante().getTalla() : null;
        for (DetalleFichaTecnica df : detalle.getFicha().getDetalles()) {
            BigDecimal requerido = df.getConsumoRequeridoPorTalla(paresPendientesProgramar, talla);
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

    /**
     * Inicializa las relaciones que usan la vista de produccion.
     * Se ejecuta dentro de la transaccion de listarOrdenes porque
     * spring.jpa.open-in-view esta deshabilitado.
     */
    private void inicializarOrden(OrdenProduccion orden) {
        if (orden == null) {
            return;
        }
        if (orden.getPedido() != null) {
            orden.getPedido().getCodigo();
            if (orden.getPedido().getCliente() != null) {
                orden.getPedido().getCliente().getNombreRazonSocial();
            }
        }
        if (orden.getUsuario() != null) {
            orden.getUsuario().getNombreUsuario();
        }
        orden.getDetalles().forEach(det -> {
            if (det.getVariante() != null) {
                det.getVariante().getCodigoSku();
                det.getVariante().getImagenEfectiva();
                det.getVariante().getPrecioEfectivo();
                if (det.getVariante().getModelo() != null) {
                    det.getVariante().getModelo().getNombre();
                    det.getVariante().getModelo().getCodigo();
                }
                if (det.getVariante().getTalla() != null) {
                    det.getVariante().getTalla().getNombre();
                    det.getVariante().getTalla().getOrden();
                }
                if (det.getVariante().getColor() != null) {
                    det.getVariante().getColor().getNombre();
                    det.getVariante().getColor().getEstiloSwatch();
                }
            }
            if (det.getFicha() != null) {
                det.getFicha().getVersion();
                det.getFicha().getCostoManoObraPorPar();
                det.getFicha().getOtrosGastosPorPar();
                det.getFicha().getDetalles().forEach(df -> {
                    if (df.getMaterial() != null) {
                        df.getMaterial().getNombre();
                        df.getMaterial().getCostoPromedio();
                        if (df.getMaterial().getUnidad() != null) {
                            df.getMaterial().getUnidad().getAbreviatura();
                        }
                    }
                    df.getConsumosPorTalla().forEach(consumo -> {
                        consumo.getConsumoPorPar();
                        if (consumo.getTalla() != null) {
                            consumo.getTalla().getNombre();
                        }
                    });
                });
            }
            det.getLotes().forEach(lote -> {
                lote.getCantidadProgramada();
                lote.getEstado();
            });
            det.getRequerimientos().forEach(req -> {
                req.getCantidadRequerida();
                req.getCantidadDisponible();
                req.getCantidadFaltante();
                if (req.getMaterial() != null) {
                    req.getMaterial().getNombre();
                    if (req.getMaterial().getUnidad() != null) {
                        req.getMaterial().getUnidad().getAbreviatura();
                    }
                }
            });
        });
    }

    private void inicializarControl(ControlCalidad control) {
        if (control == null) {
            return;
        }
        if (control.getLote() != null) {
            LoteProduccion lote = control.getLote();
            lote.getCodigo();
            lote.getEstado();
            lote.getCantidadProgramada();
            if (lote.getDetalleOp() != null) {
                DetalleOrdenProduccion det = lote.getDetalleOp();
                det.getCantidadSolicitada();
                det.getCantidadProducida();
                det.getCantidadPendiente();
                if (det.getVariante() != null) {
                    det.getVariante().getCodigoSku();
                    det.getVariante().getImagenEfectiva();
                    if (det.getVariante().getModelo() != null) {
                        det.getVariante().getModelo().getNombre();
                    }
                    if (det.getVariante().getTalla() != null) {
                        det.getVariante().getTalla().getNombre();
                    }
                    if (det.getVariante().getColor() != null) {
                        det.getVariante().getColor().getNombre();
                        det.getVariante().getColor().getEstiloSwatch();
                    }
                }
                if (det.getOrdenProduccion() != null) {
                    det.getOrdenProduccion().getCodigo();
                }
            }
        }
        control.getDefectos().forEach(defecto -> {
            defecto.getCantidad();
            if (defecto.getTipoDefecto() != null) {
                defecto.getTipoDefecto().getNombre();
            }
        });
    }

    private void inicializarLote(LoteProduccion lote) {
        if (lote == null) return;
        if (lote.getDetalleOp() != null) {
            lote.getDetalleOp().getCantidadSolicitada();
            if (lote.getDetalleOp().getVariante() != null) {
                lote.getDetalleOp().getVariante().getCodigoSku();
                if (lote.getDetalleOp().getVariante().getModelo() != null) {
                    lote.getDetalleOp().getVariante().getModelo().getNombre();
                }
                if (lote.getDetalleOp().getVariante().getTalla() != null) {
                    lote.getDetalleOp().getVariante().getTalla().getNombre();
                }
                if (lote.getDetalleOp().getVariante().getColor() != null) {
                    lote.getDetalleOp().getVariante().getColor().getNombre();
                }
            }
            if (lote.getDetalleOp().getOrdenProduccion() != null) {
                lote.getDetalleOp().getOrdenProduccion().getCodigo();
            }
        }
        lote.getEtapas().forEach(e -> {
            if (e.getEtapa() != null) {
                e.getEtapa().getNombre();
            }
            if (e.getUsuario() != null) {
                e.getUsuario().getNombreUsuario();
            }
        });
        lote.getConsumos().forEach(c -> {
            if (c.getMaterial() != null) {
                c.getMaterial().getNombre();
                if (c.getMaterial().getUnidad() != null) {
                    c.getMaterial().getUnidad().getAbreviatura();
                }
            }
            if (c.getUsuarioConfirmacion() != null) {
                c.getUsuarioConfirmacion().getNombreUsuario();
            }
        });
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

    public record CapacidadProduccion(int maxPares, int maxDocenas, String materialLimitante) {}
}