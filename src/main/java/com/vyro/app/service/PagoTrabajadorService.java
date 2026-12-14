package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.util.CalculoPagoTrabajo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
public class PagoTrabajadorService {

    private static final List<String> FRECUENCIAS_VALIDAS =
            List.of("SEGUN_LIQUIDACION", "SEMANAL", "QUINCENAL", "MENSUAL");

    private final TrabajadorRepository trabajadorRepo;
    private final TarifaTrabajadorRepository tarifaRepo;
    private final RegistroTrabajoRepository registroRepo;
    private final MovimientoTrabajadorRepository movimientoRepo;
    private final LiquidacionTrabajadorRepository liquidacionRepo;
    private final PagoTrabajadorRepository pagoRepo;
    private final UsuarioRepository usuarioRepo;
    private final ModeloRepository modeloRepo;
    private final EtapaProduccionRepository etapaRepo;
    private final LoteProduccionRepository loteRepo;

    public PagoTrabajadorService(TrabajadorRepository trabajadorRepo,
                                 TarifaTrabajadorRepository tarifaRepo,
                                 RegistroTrabajoRepository registroRepo,
                                 MovimientoTrabajadorRepository movimientoRepo,
                                 LiquidacionTrabajadorRepository liquidacionRepo,
                                 PagoTrabajadorRepository pagoRepo,
                                 UsuarioRepository usuarioRepo,
                                 ModeloRepository modeloRepo,
                                 EtapaProduccionRepository etapaRepo,
                                 LoteProduccionRepository loteRepo) {
        this.trabajadorRepo = trabajadorRepo;
        this.tarifaRepo = tarifaRepo;
        this.registroRepo = registroRepo;
        this.movimientoRepo = movimientoRepo;
        this.liquidacionRepo = liquidacionRepo;
        this.pagoRepo = pagoRepo;
        this.usuarioRepo = usuarioRepo;
        this.modeloRepo = modeloRepo;
        this.etapaRepo = etapaRepo;
        this.loteRepo = loteRepo;
    }

    @Transactional(readOnly = true)
    public List<TarifaTrabajador> listarTarifasActivas() {
        return tarifaRepo.findByEstadoTrueOrderByIdTarifaDesc();
    }

    @Transactional(readOnly = true)
    public List<RegistroTrabajo> listarTrabajos(Integer trabajadorId) {
        List<RegistroTrabajo> registros = trabajadorId != null
                ? registroRepo.findByTrabajadorIdTrabajadorOrderByFechaDesc(trabajadorId)
                : registroRepo.findTop40ByOrderByFechaDesc();
        registros.forEach(this::inicializarRegistro);
        return registros;
    }

    /**
     * Calcula la mano de obra real por par de un modelo a partir de los
     * registros de producción. Para no mezclar etapas distintas, se obtiene
     * el costo promedio de cada etapa y luego se suman; así un lote que pasó
     * por corte, aparado y armado refleja el trabajo completo.
     */
    @Transactional(readOnly = true)
    public CostoManoObraModelo calcularCostoManoObraModelo(Integer idModelo) {
        if (idModelo == null) {
            return new CostoManoObraModelo(BigDecimal.ZERO, false, 0);
        }
        List<RegistroTrabajo> registros = registroRepo.findByModeloIdModeloOrderByFechaDesc(idModelo);
        Map<Integer, BigDecimal[]> acumuladoPorEtapa = new LinkedHashMap<>();
        int registrosUsados = 0;

        for (RegistroTrabajo registro : registros) {
            int pares = paresConsiderados(registro);
            BigDecimal monto = registro.getMontoGenerado();
            if (pares <= 0 || monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            Integer claveEtapa = registro.getEtapa() != null
                    ? registro.getEtapa().getIdEtapa() : 0;
            BigDecimal[] acumulado = acumuladoPorEtapa.computeIfAbsent(
                    claveEtapa, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            acumulado[0] = acumulado[0].add(monto);
            acumulado[1] = acumulado[1].add(BigDecimal.valueOf(pares));
            registrosUsados++;
        }

        if (registrosUsados == 0) {
            return new CostoManoObraModelo(BigDecimal.ZERO, false, 0);
        }

        BigDecimal costoPorPar = BigDecimal.ZERO;
        for (BigDecimal[] etapa : acumuladoPorEtapa.values()) {
            if (etapa[1].compareTo(BigDecimal.ZERO) > 0) {
                costoPorPar = costoPorPar.add(
                        etapa[0].divide(etapa[1], CalculoPagoTrabajo.ESCALA_CANTIDAD, RoundingMode.HALF_UP));
            }
        }
        return new CostoManoObraModelo(
                costoPorPar.setScale(CalculoPagoTrabajo.ESCALA_CANTIDAD, RoundingMode.HALF_UP),
                true,
                registrosUsados);
    }

    private int paresConsiderados(RegistroTrabajo registro) {
        String tipo = CalculoPagoTrabajo.normalizarTipoCantidad(registro.getTipoCantidadPago());
        return switch (tipo) {
            case CalculoPagoTrabajo.TIPO_APROBADOS -> n(registro.getParesAprobados());
            case CalculoPagoTrabajo.TIPO_TERMINADOS -> n(registro.getParesTerminados());
            default -> n(registro.getParesTrabajados());
        };
    }

    @Transactional(readOnly = true)
    public List<MovimientoTrabajador> listarMovimientos(Integer trabajadorId) {
        List<MovimientoTrabajador> movimientos = trabajadorId != null
                ? movimientoRepo.findByTrabajadorIdTrabajadorOrderByFechaDesc(trabajadorId)
                : movimientoRepo.findTop30ByOrderByFechaDesc();
        movimientos.forEach(m -> {
            if (m.getTrabajador() != null) m.getTrabajador().getNombreCompleto();
            if (m.getUsuario() != null) m.getUsuario().getNombreUsuario();
        });
        return movimientos;
    }

    @Transactional(readOnly = true)
    public List<LiquidacionTrabajador> listarLiquidaciones(Integer trabajadorId) {
        List<LiquidacionTrabajador> liquidaciones = trabajadorId != null
                ? liquidacionRepo.findByTrabajadorIdTrabajadorOrderByFechaGeneracionDesc(trabajadorId)
                : liquidacionRepo.findAllByOrderByFechaGeneracionDesc();
        liquidaciones.forEach(liq -> {
            if (liq.getTrabajador() != null) liq.getTrabajador().getNombreCompleto();
            liq.getPagos().forEach(p -> {
                if (p.getUsuario() != null) p.getUsuario().getNombreUsuario();
            });
        });
        return liquidaciones;
    }

    @Transactional(readOnly = true)
    public List<PagoTrabajador> listarPagos(Integer trabajadorId) {
        List<PagoTrabajador> pagos = trabajadorId != null
                ? pagoRepo.findByLiquidacionTrabajadorIdTrabajadorOrderByFechaDesc(trabajadorId)
                : pagoRepo.findTop30ByOrderByFechaDesc();
        pagos.forEach(p -> {
            if (p.getUsuario() != null) p.getUsuario().getNombreUsuario();
            if (p.getLiquidacion() != null) {
                p.getLiquidacion().getEstado();
                if (p.getLiquidacion().getTrabajador() != null) {
                    p.getLiquidacion().getTrabajador().getNombreCompleto();
                }
            }
        });
        return pagos;
    }

    @Transactional(readOnly = true)
    public BigDecimal totalSinLiquidar(Integer trabajadorId) {
        return registroRepo.findByLiquidacionIsNullOrderByFechaDesc().stream()
                .filter(r -> trabajadorId == null || r.getTrabajador().getIdTrabajador().equals(trabajadorId))
                .map(RegistroTrabajo::getMontoGenerado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional(readOnly = true)
    public BigDecimal totalAdelantosPendientes(Integer trabajadorId) {
        return movimientoRepo.findByAplicadoFalseOrderByFechaDesc().stream()
                .filter(m -> trabajadorId == null || m.getTrabajador().getIdTrabajador().equals(trabajadorId))
                .map(MovimientoTrabajador::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional(readOnly = true)
    public BigDecimal totalPorPagarLiquidaciones(Integer trabajadorId) {
        return listarLiquidaciones(trabajadorId).stream()
                .filter(l -> !"ANULADO".equals(l.getEstado()))
                .map(LiquidacionTrabajador::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Registro manual compatible con la pantalla anterior. La cantidad se
     * interpreta en la unidad de la tarifa (par o docena) y se aplican las
     * reglas configuradas.
     */
    @Transactional
    public void registrarTrabajo(Integer idTrabajador, Integer idTarifa, BigDecimal cantidad,
                                 LocalDate fechaTrabajo, String observacion) {
        if (cantidad == null || cantidad.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La cantidad trabajada debe ser mayor a cero.");
        }

        Trabajador trabajador = trabajadorRepo.findById(idTrabajador)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));
        TarifaTrabajador tarifa = tarifaRepo.findById(idTarifa)
                .orElseThrow(() -> new IllegalArgumentException("Tarifa no encontrada."));

        if (tarifa.getTrabajador() != null
                && !tarifa.getTrabajador().getIdTrabajador().equals(idTrabajador)) {
            throw new IllegalArgumentException("La tarifa seleccionada no pertenece a ese trabajador.");
        }
        if (!Boolean.TRUE.equals(tarifa.getEstado())) {
            throw new IllegalArgumentException("No se puede registrar trabajo con una tarifa histórica o cerrada.");
        }

        String base = CalculoPagoTrabajo.normalizarBase(tarifa.getBaseCalculo());
        int pares = paresExactos(cantidad, base);
        if (pares <= 0) {
            throw new IllegalArgumentException("La cantidad equivale a cero pares.");
        }

        CalculoPagoTrabajo.Resultado resultado = CalculoPagoTrabajo.calcular(
                pares, pares, pares, 0, 0,
                tarifa.getMonto(), base,
                tarifa.getTipoCantidadPago(), tarifa.getReglaFraccion());

        RegistroTrabajo reg = nuevoRegistro(trabajador, tarifa, null, null, null,
                resultado, fechaTrabajo, observacion);
        registroRepo.save(reg);
    }

    /**
     * Registra trabajo usando la tarifa aplicable al trabajador y modelo.
     * Las cantidades son acumuladas de un lote o etapa, no importes.
     */
    @Transactional
    public RegistroTrabajo registrarTrabajoPorModelo(Integer idTrabajador, Integer idModelo,
                                                     Integer idEtapa, int paresTrabajados,
                                                     int paresTerminados, int paresAprobados,
                                                     int paresRechazados, int paresReparables,
                                                     LocalDate fechaTrabajo, String observacion) {
        validarCantidadesCalidad(paresTrabajados, paresTerminados, paresAprobados,
                paresRechazados, paresReparables, Integer.MAX_VALUE);
        Trabajador trabajador = trabajadorRepo.findById(idTrabajador)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));
        Modelo modelo = idModelo != null ? modeloRepo.findById(idModelo)
                .orElseThrow(() -> new IllegalArgumentException("Modelo no encontrado.")) : null;
        EtapaProduccion etapa = idEtapa != null ? etapaRepo.findById(idEtapa)
                .orElseThrow(() -> new IllegalArgumentException("Etapa no encontrada.")) : null;
        TarifaTrabajador tarifa = buscarTarifaAplicable(idTrabajador, idModelo, idEtapa, fechaTrabajo);
        if (tarifa.getModelo() == null && modelo != null) {
            // La tarifa general se conserva; el modelo se guarda como snapshot.
        }
        CalculoPagoTrabajo.Resultado resultado = CalculoPagoTrabajo.calcular(
                paresTrabajados, paresTerminados, paresAprobados, paresRechazados, paresReparables,
                tarifa.getMonto(), tarifa.getBaseCalculo(), tarifa.getTipoCantidadPago(),
                tarifa.getReglaFraccion());
        RegistroTrabajo reg = nuevoRegistro(trabajador, tarifa, modelo, etapa, null,
                resultado, fechaTrabajo, observacion);
        return registroRepo.save(reg);
    }

    /**
     * Registra un avance acumulado de un lote. La clave de origen evita pagar
     * dos veces el mismo avance. Si el lote ya tenía un registro, se recalcula
     * el total permitido y se agrega únicamente el delta.
     */
    @Transactional
    public ResultadoAvance registrarAvanceLote(Integer idTrabajador, Integer idTarifa,
                                               Integer idLote, Integer idModelo, Integer idEtapa,
                                               int paresTrabajadosAcum, int paresTerminadosAcum,
                                               int paresAprobadosAcum, int paresRechazadosAcum,
                                               int paresReparablesAcum, LocalDate fechaTrabajo,
                                               String observacion) {
        if (idLote == null) {
            throw new IllegalArgumentException("Selecciona un lote para registrar el avance.");
        }
        LoteProduccion lote = loteRepo.findById(idLote)
                .orElseThrow(() -> new IllegalArgumentException("Lote no encontrado."));
        int maximo = lote.getCantidadProgramada() != null ? lote.getCantidadProgramada() : 0;
        validarCantidadesCalidad(paresTrabajadosAcum, paresTerminadosAcum, paresAprobadosAcum,
                paresRechazadosAcum, paresReparablesAcum, maximo);
        if (paresTrabajadosAcum <= 0 && paresTerminadosAcum <= 0 && paresAprobadosAcum <= 0) {
            throw new IllegalArgumentException("El avance debe registrar al menos un par trabajado o terminado.");
        }

        Trabajador trabajador = trabajadorRepo.findById(idTrabajador)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));
        Modelo modelo = idModelo != null ? modeloRepo.findById(idModelo)
                .orElseThrow(() -> new IllegalArgumentException("Modelo no encontrado."))
                : (lote.getDetalleOp() != null && lote.getDetalleOp().getVariante() != null
                    ? lote.getDetalleOp().getVariante().getModelo() : null);
        EtapaProduccion etapa = idEtapa != null ? etapaRepo.findById(idEtapa)
                .orElseThrow(() -> new IllegalArgumentException("Etapa no encontrada."))
                : (lote.getEtapaActual() != null ? lote.getEtapaActual().getEtapa() : null);

        TarifaTrabajador tarifa = idTarifa != null
                ? tarifaRepo.findById(idTarifa).orElseThrow(() -> new IllegalArgumentException("Tarifa no encontrada."))
                : buscarTarifaAplicable(idTrabajador, modelo != null ? modelo.getIdModelo() : null,
                    etapa != null ? etapa.getIdEtapa() : null, fechaTrabajo);
        if (tarifa.getTrabajador() != null
                && !tarifa.getTrabajador().getIdTrabajador().equals(idTrabajador)) {
            throw new IllegalArgumentException("La tarifa seleccionada no pertenece a ese trabajador.");
        }
        if (!Boolean.TRUE.equals(tarifa.getEstado())) {
            throw new IllegalArgumentException("No se puede registrar trabajo con una tarifa histórica o cerrada.");
        }
        if (modelo != null && tarifa.getModelo() != null
                && !tarifa.getModelo().getIdModelo().equals(modelo.getIdModelo())) {
            throw new IllegalArgumentException("La tarifa seleccionada no corresponde al modelo del lote.");
        }

        String clave = String.format("LOTE:%d:TRAB:%d:TARIFA:%d:MODELO:%s:ETAPA:%s",
                idLote, idTrabajador, tarifa.getIdTarifa(),
                modelo != null ? modelo.getIdModelo() : "GENERAL",
                etapa != null ? etapa.getIdEtapa() : "GENERAL");
        Optional<RegistroTrabajo> existenteOpt = registroRepo.findByClaveOrigen(clave);
        if (existenteOpt.isPresent() && existenteOpt.get().getLiquidacion() != null) {
            throw new IllegalArgumentException("El avance de este lote ya fue liquidado; no se puede modificar.");
        }

        int trabajadosPrevios = 0;
        int terminadosPrevios = 0;
        int aprobadosPrevios = 0;
        int rechazadosPrevios = 0;
        int reparablesPrevios = 0;
        BigDecimal montoPrevio = BigDecimal.ZERO;
        BigDecimal cantidadPagadaPrevia = BigDecimal.ZERO;
        RegistroTrabajo registro = existenteOpt.orElse(null);

        // Un avance ya generado conserva la tarifa y la regla con las que nació.
        // Solo el primer avance toma los valores actuales de la tarifa.
        BigDecimal tarifaAplicada = registro != null && registro.getTarifaMonto() != null
                && registro.getTarifaMonto().compareTo(BigDecimal.ZERO) > 0
                ? registro.getTarifaMonto() : tarifa.getMonto();
        String baseAplicada = registro != null && registro.getBaseCalculo() != null
                ? registro.getBaseCalculo() : tarifa.getBaseCalculo();
        String tipoAplicado = registro != null && registro.getTipoCantidadPago() != null
                ? registro.getTipoCantidadPago() : tarifa.getTipoCantidadPago();
        String reglaAplicada = registro != null && registro.getReglaFraccion() != null
                ? registro.getReglaFraccion() : tarifa.getReglaFraccion();

        if (registro != null) {
            trabajadosPrevios = n(registro.getParesTrabajados());
            terminadosPrevios = n(registro.getParesTerminados());
            aprobadosPrevios = n(registro.getParesAprobados());
            rechazadosPrevios = n(registro.getParesRechazados());
            reparablesPrevios = n(registro.getParesReparables());
            montoPrevio = registro.getMontoGenerado() != null ? registro.getMontoGenerado() : BigDecimal.ZERO;
            CalculoPagoTrabajo.Resultado previo = CalculoPagoTrabajo.calcular(
                    trabajadosPrevios, terminadosPrevios, aprobadosPrevios, rechazadosPrevios,
                    reparablesPrevios, tarifaAplicada, baseAplicada, tipoAplicado, reglaAplicada);
            cantidadPagadaPrevia = previo.cantidadPagada();
        }

        // Los pares trabajados y terminados son hitos físicos: una vez alcanzados
        // no pueden retroceder. En cambio, aprobados/reparables/rechazados son
        // clasificaciones de calidad y sí pueden reclasificarse (por ejemplo, un
        // par reparable que luego se aprueba). Lo que nunca puede bajar es la
        // cantidad que se está pagando ni el importe ya generado.
        boolean disminuyeHitoFisico = paresTrabajadosAcum < trabajadosPrevios
                || paresTerminadosAcum < terminadosPrevios;
        boolean disminuyeCantidadPagada = switch (CalculoPagoTrabajo
                .normalizarTipoCantidad(tipoAplicado)) {
            case CalculoPagoTrabajo.TIPO_APROBADOS -> paresAprobadosAcum < aprobadosPrevios;
            case CalculoPagoTrabajo.TIPO_TERMINADOS -> paresTerminadosAcum < terminadosPrevios;
            default -> paresTrabajadosAcum < trabajadosPrevios;
        };
        if (disminuyeHitoFisico || disminuyeCantidadPagada) {
            throw new IllegalArgumentException(
                    "Los avances acumulados no pueden disminuir. Registra una corrección con un nuevo avance.");
        }

        CalculoPagoTrabajo.Resultado resultado = CalculoPagoTrabajo.calcular(
                paresTrabajadosAcum, paresTerminadosAcum, paresAprobadosAcum,
                paresRechazadosAcum, paresReparablesAcum,
                tarifaAplicada, baseAplicada, tipoAplicado, reglaAplicada);
        BigDecimal montoTotal = resultado.monto();
        if (montoTotal.compareTo(montoPrevio) < 0) {
            throw new IllegalArgumentException(
                    "El nuevo cálculo reduce un importe ya generado. Ajusta la cantidad o la regla de pago.");
        }
        BigDecimal deltaMonto = montoTotal.subtract(montoPrevio);
        BigDecimal deltaCantidad = resultado.cantidadPagada().subtract(cantidadPagadaPrevia);

        boolean huboCambioCantidades = trabajadosPrevios != paresTrabajadosAcum
                || terminadosPrevios != paresTerminadosAcum
                || aprobadosPrevios != paresAprobadosAcum
                || rechazadosPrevios != paresRechazadosAcum
                || reparablesPrevios != paresReparablesAcum;
        if (!huboCambioCantidades && registro != null) {
            return new ResultadoAvance(registro, montoPrevio, BigDecimal.ZERO);
        }

        if (registro == null) {
            registro = new RegistroTrabajo();
            registro.setClaveOrigen(clave);
        }
        registro.setTrabajador(trabajador);
        registro.setTarifa(tarifa);
        registro.setModelo(modelo);
        registro.setIdLote(idLote);
        registro.setEtapa(etapa);
        registro.setFecha(fechaRegistro(fechaTrabajo));
        registro.setCantidad(resultado.cantidadPagada().compareTo(BigDecimal.ZERO) > 0
                ? resultado.cantidadPagada() : resultado.cantidadExacta());
        registro.setCantidadBase(resultado.cantidadExacta());
        registro.setUnidadCalculo(tarifa.getModalidad() != null
                ? tarifa.getModalidad().getNombre() : resultado.baseCalculo());
        registro.setMontoGenerado(montoTotal);
        registro.setParesTrabajados(paresTrabajadosAcum);
        registro.setParesTerminados(paresTerminadosAcum);
        registro.setParesAprobados(paresAprobadosAcum);
        registro.setParesRechazados(paresRechazadosAcum);
        registro.setParesReparables(paresReparablesAcum);
        registro.setTarifaMonto(tarifaAplicada);
        registro.setTarifaModalidad(tarifa.getModalidad() != null ? tarifa.getModalidad().getNombre() : null);
        registro.setBaseCalculo(resultado.baseCalculo());
        registro.setTipoCantidadPago(resultado.tipoCantidadPago());
        registro.setReglaFraccion(resultado.reglaFraccion());
        registro.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        aplicarSnapshotModelo(registro, modelo);

        AvanceTrabajo avance = new AvanceTrabajo();
        avance.setFecha(LocalDateTime.now());
        avance.setParesTrabajados(paresTrabajadosAcum - trabajadosPrevios);
        avance.setParesTerminados(paresTerminadosAcum - terminadosPrevios);
        avance.setParesAprobados(paresAprobadosAcum - aprobadosPrevios);
        avance.setParesRechazados(paresRechazadosAcum - rechazadosPrevios);
        avance.setParesReparables(paresReparablesAcum - reparablesPrevios);
        avance.setCantidadPago(deltaCantidad);
        avance.setMontoDelta(deltaMonto);
        avance.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        registro.agregarAvance(avance);

        registroRepo.save(registro);
        return new ResultadoAvance(registro, montoTotal, deltaMonto);
    }

    @Transactional(readOnly = true)
    public TarifaTrabajador buscarTarifaAplicable(Integer idTrabajador, Integer idModelo,
                                                  Integer idEtapa, LocalDate fecha) {
        LocalDate fechaAplicacion = fecha != null ? fecha : LocalDate.now();
        List<TarifaTrabajador> candidatas = tarifaRepo.findByEstadoTrueOrderByIdTarifaDesc().stream()
                .filter(t -> t.aplicaA(idTrabajador, idModelo, fechaAplicacion))
                .filter(t -> idEtapa == null || t.getEtapa() == null
                        || t.getEtapa().getIdEtapa().equals(idEtapa))
                .sorted(Comparator
                        .comparingInt(TarifaTrabajador::getPrioridadAplicacion).reversed()
                        .thenComparing(t -> t.getEtapa() != null && idEtapa != null
                                && t.getEtapa().getIdEtapa().equals(idEtapa), Comparator.reverseOrder())
                        .thenComparing(t -> t.getFechaInicio() == null ? LocalDate.MIN : t.getFechaInicio(),
                                Comparator.reverseOrder())
                        .thenComparing(t -> t.getIdTarifa() == null ? 0 : t.getIdTarifa(),
                                Comparator.reverseOrder()))
                .toList();
        return candidatas.stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "No hay una tarifa activa para el trabajador"
                        + (idModelo != null ? " y el modelo seleccionado" : "")
                        + ". Configura la tarifa en Trabajadores."));
    }

    @Transactional(readOnly = true)
    public List<LotePagoDisponible> listarLotesParaPago() {
        return loteRepo.findAllByOrderByIdLoteDesc().stream()
                .map(lote -> {
                    String sku = "";
                    String modelo = "";
                    if (lote.getDetalleOp() != null && lote.getDetalleOp().getVariante() != null) {
                        var variante = lote.getDetalleOp().getVariante();
                        sku = variante.getCodigoSku();
                        if (variante.getModelo() != null) modelo = variante.getModelo().getNombre();
                    }
                    return new LotePagoDisponible(
                            lote.getIdLote(), lote.getCodigo(), sku, modelo,
                            lote.getCantidadProgramada(), lote.getCantidadTerminada(), lote.getEstado());
                })
                .toList();
    }

    @Transactional
    public void registrarMovimiento(Integer idTrabajador, String tipoMovimiento,
                                    BigDecimal monto, String motivo, String nombreUsuario) {
        if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto debe ser mayor a cero.");
        }
        String tipo = tipoMovimiento.trim().toUpperCase();
        if (!"ADELANTO".equals(tipo) && !"DESCUENTO".equals(tipo)) {
            throw new IllegalArgumentException("Tipo de movimiento no válido.");
        }

        Trabajador trabajador = trabajadorRepo.findById(idTrabajador)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));
        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        MovimientoTrabajador mov = new MovimientoTrabajador();
        mov.setTrabajador(trabajador);
        mov.setUsuario(usuario);
        mov.setTipoMovimiento(tipo);
        mov.setMonto(monto);
        mov.setMotivo(motivo != null && !motivo.isBlank() ? motivo.trim() : tipo);
        mov.setAplicado(false);

        movimientoRepo.save(mov);
    }

    @Transactional
    public void generarLiquidacion(Integer idTrabajador, LocalDate fechaInicio, LocalDate fechaFin) {
        generarLiquidacion(idTrabajador, fechaInicio, fechaFin, "SEGUN_LIQUIDACION");
    }

    @Transactional
    public void generarLiquidacion(Integer idTrabajador, LocalDate fechaInicio, LocalDate fechaFin,
                                   String frecuencia) {
        if (fechaInicio == null || fechaFin == null || fechaFin.isBefore(fechaInicio)) {
            throw new IllegalArgumentException("El rango de fechas de la liquidación no es válido.");
        }
        String frecuenciaNormalizada = frecuencia == null || frecuencia.isBlank()
                ? "SEGUN_LIQUIDACION" : frecuencia.trim().toUpperCase();
        if (!FRECUENCIAS_VALIDAS.contains(frecuenciaNormalizada)) {
            throw new IllegalArgumentException("Frecuencia de liquidación no válida.");
        }

        Trabajador trabajador = trabajadorRepo.findById(idTrabajador)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));

        LocalDateTime desde = fechaInicio.atStartOfDay();
        LocalDateTime hasta = fechaFin.atTime(LocalTime.MAX);

        List<RegistroTrabajo> trabajos = registroRepo
                .findByTrabajadorIdTrabajadorAndLiquidacionIsNullAndFechaBetween(idTrabajador, desde, hasta);

        if (trabajos.isEmpty()) {
            throw new IllegalArgumentException("No hay trabajos pendientes de liquidar para "
                    + trabajador.getNombreCompleto() + " entre " + fechaInicio + " y " + fechaFin + ".");
        }

        BigDecimal montoBruto = trabajos.stream()
                .map(RegistroTrabajo::getMontoGenerado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<MovimientoTrabajador> movimientosPendientes = movimientoRepo
                .findByTrabajadorIdTrabajadorAndAplicadoFalse(idTrabajador);

        BigDecimal totalAdelantos = movimientosPendientes.stream()
                .filter(m -> "ADELANTO".equals(m.getTipoMovimiento()))
                .map(MovimientoTrabajador::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalDescuentos = movimientosPendientes.stream()
                .filter(m -> "DESCUENTO".equals(m.getTipoMovimiento()))
                .map(MovimientoTrabajador::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal montoNeto = montoBruto.subtract(totalAdelantos).subtract(totalDescuentos);
        if (montoNeto.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(
                    "Los adelantos y descuentos pendientes (S/ " + totalAdelantos.add(totalDescuentos)
                    + ") superan el monto bruto generado (S/ " + montoBruto
                    + "). Registra más producción antes de cerrar la liquidación."
            );
        }

        LiquidacionTrabajador liq = new LiquidacionTrabajador();
        liq.setTrabajador(trabajador);
        liq.setFechaInicio(fechaInicio);
        liq.setFechaFin(fechaFin);
        liq.setMontoBruto(montoBruto);
        liq.setMontoAdelantos(totalAdelantos);
        liq.setMontoDescuentos(totalDescuentos);
        liq.setMontoNeto(montoNeto);
        liq.setFrecuencia(frecuenciaNormalizada);
        liq.setEstado(montoNeto.compareTo(BigDecimal.ZERO) == 0 ? "PAGADO" : "PENDIENTE");

        liq = liquidacionRepo.save(liq);

        for (RegistroTrabajo r : trabajos) {
            r.setLiquidacion(liq);
            registroRepo.save(r);
        }

        for (MovimientoTrabajador m : movimientosPendientes) {
            m.setLiquidacion(liq);
            m.setAplicado(true);
            movimientoRepo.save(m);
        }
    }

    @Transactional
    public void registrarPago(Integer idLiquidacion, BigDecimal monto, String metodoPago,
                              String referencia, String observacion, String nombreUsuario) {
        if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El importe del pago debe ser mayor a cero.");
        }

        LiquidacionTrabajador liq = liquidacionRepo.findById(idLiquidacion)
                .orElseThrow(() -> new IllegalArgumentException("Liquidación no encontrada."));
        if ("ANULADO".equals(liq.getEstado())) {
            throw new IllegalArgumentException("No se puede pagar una liquidación anulada.");
        }

        BigDecimal saldoActual = liq.getSaldoPendiente();
        if (saldoActual.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Esta liquidación ya fue cancelada por completo.");
        }
        if (monto.compareTo(saldoActual) > 0) {
            throw new IllegalArgumentException("El monto ingresado (S/ " + monto
                    + ") supera el saldo pendiente (S/ " + saldoActual + ").");
        }

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        PagoTrabajador pago = new PagoTrabajador();
        pago.setLiquidacion(liq);
        pago.setUsuario(usuario);
        pago.setMonto(monto);
        pago.setMetodoPago(metodoPago.trim().toUpperCase());
        pago.setReferencia(referencia != null && !referencia.isBlank() ? referencia.trim() : null);
        pago.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        pagoRepo.save(pago);
        // Mantiene sincronizada la colección en memoria para saldos y pagos
        // consecutivos dentro de la misma transacción.
        liq.getPagos().add(pago);

        BigDecimal nuevoSaldo = saldoActual.subtract(monto);
        liq.setEstado(nuevoSaldo.compareTo(BigDecimal.ZERO) <= 0 ? "PAGADO" : "PARCIAL");
        liquidacionRepo.save(liq);
    }

    private RegistroTrabajo nuevoRegistro(Trabajador trabajador, TarifaTrabajador tarifa,
                                          Modelo modelo, EtapaProduccion etapa, Integer idLote,
                                          CalculoPagoTrabajo.Resultado resultado,
                                          LocalDate fechaTrabajo, String observacion) {
        RegistroTrabajo reg = new RegistroTrabajo();
        reg.setTrabajador(trabajador);
        reg.setTarifa(tarifa);
        reg.setModelo(modelo);
        reg.setIdLote(idLote);
        reg.setEtapa(etapa != null ? etapa : tarifa.getEtapa());
        reg.setFecha(fechaRegistro(fechaTrabajo));
        reg.setCantidad(resultado.cantidadPagada().compareTo(BigDecimal.ZERO) > 0
                ? resultado.cantidadPagada() : resultado.cantidadExacta());
        reg.setCantidadBase(resultado.cantidadExacta());
        reg.setUnidadCalculo(tarifa.getModalidad() != null
                ? tarifa.getModalidad().getNombre() : resultado.baseCalculo());
        reg.setMontoGenerado(resultado.monto());
        reg.setParesTrabajados(resultado.paresTrabajados());
        reg.setParesTerminados(resultado.paresTerminados());
        reg.setParesAprobados(resultado.paresAprobados());
        reg.setParesRechazados(resultado.paresRechazados());
        reg.setParesReparables(resultado.paresReparables());
        reg.setTarifaMonto(tarifa.getMonto());
        reg.setTarifaModalidad(tarifa.getModalidad() != null ? tarifa.getModalidad().getNombre() : null);
        reg.setBaseCalculo(resultado.baseCalculo());
        reg.setTipoCantidadPago(resultado.tipoCantidadPago());
        reg.setReglaFraccion(resultado.reglaFraccion());
        reg.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);
        aplicarSnapshotModelo(reg, modelo != null ? modelo : tarifa.getModelo());
        return reg;
    }

    private void aplicarSnapshotModelo(RegistroTrabajo reg, Modelo modelo) {
        if (modelo != null) {
            reg.setModelo(modelo);
            reg.setModeloCodigo(modelo.getCodigo());
            reg.setModeloNombre(modelo.getNombre());
        }
    }

    private LocalDateTime fechaRegistro(LocalDate fechaTrabajo) {
        return fechaTrabajo != null ? LocalDateTime.of(fechaTrabajo, LocalTime.NOON) : LocalDateTime.now();
    }

    private void validarCantidadesCalidad(int trabajados, int terminados, int aprobados,
                                          int rechazados, int reparables, int maximo) {
        if (trabajados < 0 || terminados < 0 || aprobados < 0 || rechazados < 0 || reparables < 0) {
            throw new IllegalArgumentException("Las cantidades de pares no pueden ser negativas.");
        }
        if (maximo != Integer.MAX_VALUE
                && (trabajados > maximo || terminados > maximo || aprobados > maximo)) {
            throw new IllegalArgumentException("Las cantidades no pueden superar los pares del lote (" + maximo + ").");
        }
        if (terminados > trabajados) {
            throw new IllegalArgumentException("Los pares terminados no pueden superar los pares trabajados.");
        }
        if (aprobados > terminados) {
            throw new IllegalArgumentException("Los pares aprobados no pueden superar los pares terminados.");
        }
        if (aprobados + rechazados + reparables > terminados) {
            throw new IllegalArgumentException(
                    "Aprobados + rechazados + reparables no puede superar los pares terminados.");
        }
    }

    private void inicializarRegistro(RegistroTrabajo reg) {
        if (reg == null) return;
        if (reg.getTrabajador() != null) reg.getTrabajador().getNombreCompleto();
        if (reg.getTarifa() != null) {
            reg.getTarifa().getMonto();
            if (reg.getTarifa().getModalidad() != null) reg.getTarifa().getModalidad().getNombre();
            if (reg.getTarifa().getEtapa() != null) reg.getTarifa().getEtapa().getNombre();
        }
        if (reg.getEtapa() != null) reg.getEtapa().getNombre();
        if (reg.getLiquidacion() != null) reg.getLiquidacion().getEstado();
        reg.getAvances().forEach(a -> a.getMontoDelta());
    }

    private int n(Integer valor) {
        return valor == null ? 0 : Math.max(valor, 0);
    }

    /**
     * Convierte una cantidad expresada en pares o docenas a pares enteros sin
     * redondear silenciosamente. Por ejemplo, 0.5 docenas = 6 pares, pero
     * 0.33 docenas = 3.96 pares se rechaza porque no representa pares completos.
     */
    private int paresExactos(BigDecimal cantidad, String base) {
        BigDecimal pares = CalculoPagoTrabajo.BASE_DOCENA.equals(base)
                ? cantidad.multiply(BigDecimal.valueOf(12))
                : cantidad;
        try {
            return pares.stripTrailingZeros().intValueExact();
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(
                    "La cantidad debe representar pares completos; no se redondea automáticamente.");
        }
    }

    public record LotePagoDisponible(Integer idLote, String codigo, String sku, String modelo,
                                     Integer cantidadProgramada, Integer cantidadTerminada,
                                     String estado) {
    }

    public record ResultadoAvance(RegistroTrabajo registro, BigDecimal montoTotal,
                                  BigDecimal montoDelta) {
    }

    public record CostoManoObraModelo(BigDecimal costoPorPar, boolean real, int registrosUsados) {
    }
}
