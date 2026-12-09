package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Service
public class PagoTrabajadorService {

    private final TrabajadorRepository trabajadorRepo;
    private final TarifaTrabajadorRepository tarifaRepo;
    private final RegistroTrabajoRepository registroRepo;
    private final MovimientoTrabajadorRepository movimientoRepo;
    private final LiquidacionTrabajadorRepository liquidacionRepo;
    private final PagoTrabajadorRepository pagoRepo;
    private final UsuarioRepository usuarioRepo;

    public PagoTrabajadorService(TrabajadorRepository trabajadorRepo,
                                 TarifaTrabajadorRepository tarifaRepo,
                                 RegistroTrabajoRepository registroRepo,
                                 MovimientoTrabajadorRepository movimientoRepo,
                                 LiquidacionTrabajadorRepository liquidacionRepo,
                                 PagoTrabajadorRepository pagoRepo,
                                 UsuarioRepository usuarioRepo) {
        this.trabajadorRepo = trabajadorRepo;
        this.tarifaRepo = tarifaRepo;
        this.registroRepo = registroRepo;
        this.movimientoRepo = movimientoRepo;
        this.liquidacionRepo = liquidacionRepo;
        this.pagoRepo = pagoRepo;
        this.usuarioRepo = usuarioRepo;
    }

    public List<TarifaTrabajador> listarTarifasActivas() {
        return tarifaRepo.findByEstadoTrueOrderByTrabajadorApellidosAsc();
    }

    public List<RegistroTrabajo> listarTrabajos(Integer trabajadorId) {
        return trabajadorId != null
                ? registroRepo.findByTrabajadorIdTrabajadorOrderByFechaDesc(trabajadorId)
                : registroRepo.findTop40ByOrderByFechaDesc();
    }

    public List<MovimientoTrabajador> listarMovimientos(Integer trabajadorId) {
        return trabajadorId != null
                ? movimientoRepo.findByTrabajadorIdTrabajadorOrderByFechaDesc(trabajadorId)
                : movimientoRepo.findTop30ByOrderByFechaDesc();
    }

    public List<LiquidacionTrabajador> listarLiquidaciones(Integer trabajadorId) {
        return trabajadorId != null
                ? liquidacionRepo.findByTrabajadorIdTrabajadorOrderByFechaGeneracionDesc(trabajadorId)
                : liquidacionRepo.findAllByOrderByFechaGeneracionDesc();
    }

    public List<PagoTrabajador> listarPagos(Integer trabajadorId) {
        return trabajadorId != null
                ? pagoRepo.findByLiquidacionTrabajadorIdTrabajadorOrderByFechaDesc(trabajadorId)
                : pagoRepo.findTop30ByOrderByFechaDesc();
    }

    public BigDecimal totalSinLiquidar(Integer trabajadorId) {
        return registroRepo.findByLiquidacionIsNullOrderByFechaDesc().stream()
                .filter(r -> trabajadorId == null || r.getTrabajador().getIdTrabajador().equals(trabajadorId))
                .map(RegistroTrabajo::getMontoGenerado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal totalAdelantosPendientes(Integer trabajadorId) {
        return movimientoRepo.findByAplicadoFalseOrderByFechaDesc().stream()
                .filter(m -> trabajadorId == null || m.getTrabajador().getIdTrabajador().equals(trabajadorId))
                .map(MovimientoTrabajador::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal totalPorPagarLiquidaciones(Integer trabajadorId) {
        return listarLiquidaciones(trabajadorId).stream()
                .filter(l -> !"ANULADO".equals(l.getEstado()))
                .map(LiquidacionTrabajador::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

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

        if (!tarifa.getTrabajador().getIdTrabajador().equals(idTrabajador)) {
            throw new IllegalArgumentException("La tarifa seleccionada no pertenece a ese trabajador.");
        }
        if (!Boolean.TRUE.equals(tarifa.getEstado())) {
            throw new IllegalArgumentException("No se puede registrar trabajo con una tarifa histórica o cerrada.");
        }

        BigDecimal montoGenerado = cantidad.multiply(tarifa.getMonto()).setScale(2, RoundingMode.HALF_UP);
        LocalDateTime fechaRegistro = (fechaTrabajo != null)
                ? LocalDateTime.of(fechaTrabajo, LocalTime.NOON)
                : LocalDateTime.now();

        RegistroTrabajo reg = new RegistroTrabajo();
        reg.setTrabajador(trabajador);
        reg.setTarifa(tarifa);
        reg.setEtapa(tarifa.getEtapa());
        reg.setFecha(fechaRegistro);
        reg.setCantidad(cantidad);
        reg.setUnidadCalculo(tarifa.getModalidad().getNombre());
        reg.setMontoGenerado(montoGenerado);
        reg.setObservacion(observacion != null && !observacion.isBlank() ? observacion.trim() : null);

        registroRepo.save(reg);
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
        if (fechaInicio == null || fechaFin == null || fechaFin.isBefore(fechaInicio)) {
            throw new IllegalArgumentException("El rango de fechas de la liquidación no es válido.");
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

        BigDecimal nuevoSaldo = saldoActual.subtract(monto);
        liq.setEstado(nuevoSaldo.compareTo(BigDecimal.ZERO) <= 0 ? "PAGADO" : "PARCIAL");
        liquidacionRepo.save(liq);
    }
}