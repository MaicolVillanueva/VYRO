package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.util.CalculoPagoTrabajo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class TrabajadorService {

    private final AreaRepository areaRepo;
    private final EtapaProduccionRepository etapaRepo;
    private final ModalidadPagoRepository modalidadRepo;
    private final TrabajadorRepository trabajadorRepo;
    private final TarifaTrabajadorRepository tarifaRepo;
    private final ModeloRepository modeloRepo;

    public TrabajadorService(AreaRepository areaRepo,
                             EtapaProduccionRepository etapaRepo,
                             ModalidadPagoRepository modalidadRepo,
                             TrabajadorRepository trabajadorRepo,
                             TarifaTrabajadorRepository tarifaRepo,
                             ModeloRepository modeloRepo) {
        this.areaRepo = areaRepo;
        this.etapaRepo = etapaRepo;
        this.modalidadRepo = modalidadRepo;
        this.trabajadorRepo = trabajadorRepo;
        this.tarifaRepo = tarifaRepo;
        this.modeloRepo = modeloRepo;
    }

    public List<Area> listarAreasActivas() {
        return areaRepo.findByEstadoTrueOrderByNombreAsc();
    }

    public List<EtapaProduccion> listarEtapasActivas() {
        return etapaRepo.findByEstadoTrueOrderByOrdenAsc();
    }

    public List<ModalidadPago> listarModalidadesActivas() {
        return modalidadRepo.findByEstadoTrueOrderByIdModalidadAsc();
    }

    public List<Modelo> listarModelosActivos() {
        return modeloRepo.findByEstadoTrueOrderByNombreAsc();
    }

    @Transactional(readOnly = true)
    public List<Trabajador> listarTodos() {
        List<Trabajador> trabajadores = trabajadorRepo.findAllByOrderByEstadoDescApellidosAscNombresAsc();
        trabajadores.forEach(t -> t.getTarifas().size());
        return trabajadores;
    }

    @Transactional(readOnly = true)
    public List<Trabajador> listarActivos() {
        List<Trabajador> trabajadores = trabajadorRepo.findByEstadoTrueOrderByApellidosAscNombresAsc();
        trabajadores.forEach(t -> t.getTarifas().size());
        return trabajadores;
    }

    public Optional<Trabajador> buscarPorId(Integer id) {
        return trabajadorRepo.findById(id);
    }

    @Transactional(readOnly = true)
    public List<TarifaTrabajador> listarTarifas() {
        return tarifaRepo.findAllByOrderByEstadoDescFechaInicioDesc();
    }

    @Transactional
    public void guardarTrabajador(Integer idTrabajador, Integer idArea, String tipoDocumento,
                                  String numeroDocumento, String nombres, String apellidos,
                                  String telefono, String direccion, LocalDate fechaIngreso,
                                  String especialidad) {
        String docLimpio = numeroDocumento.trim();
        Optional<Trabajador> existente = trabajadorRepo.findByNumeroDocumento(docLimpio);
        if (existente.isPresent() && !existente.get().getIdTrabajador().equals(idTrabajador)) {
            throw new IllegalArgumentException("Ya existe un trabajador con el documento " + docLimpio);
        }

        Area area = areaRepo.findById(idArea)
                .orElseThrow(() -> new IllegalArgumentException("Área no encontrada."));

        Trabajador t = (idTrabajador != null)
                ? trabajadorRepo.findById(idTrabajador)
                    .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."))
                : new Trabajador();

        t.setArea(area);
        t.setTipoDocumento(tipoDocumento.trim().toUpperCase());
        t.setNumeroDocumento(docLimpio);
        t.setNombres(nombres.trim());
        t.setApellidos(apellidos.trim());
        t.setTelefono(telefono != null && !telefono.isBlank() ? telefono.trim() : null);
        t.setDireccion(direccion != null && !direccion.isBlank() ? direccion.trim() : null);
        t.setFechaIngreso(fechaIngreso != null ? fechaIngreso : LocalDate.now());
        t.setEspecialidad(especialidad != null && !especialidad.isBlank() ? especialidad.trim() : null);

        trabajadorRepo.save(t);
    }

    @Transactional
    public void cambiarEstado(Integer idTrabajador) {
        Trabajador t = trabajadorRepo.findById(idTrabajador)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));
        t.setEstado(!Boolean.TRUE.equals(t.getEstado()));
        trabajadorRepo.save(t);
    }

    @Transactional
    public void asignarTarifa(Integer idTrabajador, Integer idModalidad, Integer idEtapa,
                              BigDecimal monto, LocalDate fechaInicio) {
        asignarTarifa(idTrabajador, null, idModalidad, idEtapa, monto, fechaInicio,
                CalculoPagoTrabajo.BASE_PAR, CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEGUN_LIQUIDACION");
    }

    @Transactional
    public void asignarTarifa(Integer idTrabajador, Integer idModelo, Integer idModalidad,
                              Integer idEtapa, BigDecimal monto, LocalDate fechaInicio,
                              String baseCalculo, String tipoCantidadPago,
                              String reglaFraccion, String frecuenciaPago) {
        if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto de la tarifa debe ser mayor a cero.");
        }
        if (idTrabajador == null && idModelo == null) {
            throw new IllegalArgumentException("Selecciona un trabajador, un modelo o ambos para la tarifa.");
        }

        Trabajador trabajador = idTrabajador != null ? trabajadorRepo.findById(idTrabajador)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado.")) : null;
        Modelo modelo = idModelo != null ? modeloRepo.findById(idModelo)
                .orElseThrow(() -> new IllegalArgumentException("Modelo no encontrado.")) : null;
        ModalidadPago modalidad = modalidadRepo.findById(idModalidad)
                .orElseThrow(() -> new IllegalArgumentException("Modalidad de pago no encontrada."));
        EtapaProduccion etapa = (idEtapa != null)
                ? etapaRepo.findById(idEtapa).orElseThrow(() -> new IllegalArgumentException("Etapa no encontrada."))
                : null;

        LocalDate inicio = (fechaInicio != null) ? fechaInicio : LocalDate.now();
        String base = CalculoPagoTrabajo.normalizarBase(baseCalculo);
        String tipo = CalculoPagoTrabajo.normalizarTipoCantidad(tipoCantidadPago);
        String regla = CalculoPagoTrabajo.normalizarRegla(reglaFraccion);
        String frecuencia = frecuenciaPago == null || frecuenciaPago.isBlank()
                ? "SEGUN_LIQUIDACION" : frecuenciaPago.trim().toUpperCase();
        if (!List.of("SEGUN_LIQUIDACION", "SEMANAL", "QUINCENAL", "MENSUAL").contains(frecuencia)) {
            throw new IllegalArgumentException("Frecuencia de pago no válida.");
        }

        // Cierra la vigencia de la tarifa activa equivalente, conservando historial.
        List<TarifaTrabajador> activas = tarifaRepo.findByEstadoTrueOrderByIdTarifaDesc();
        for (TarifaTrabajador previa : activas) {
            Integer trabajadorPrevioId = previa.getTrabajador() != null
                    ? previa.getTrabajador().getIdTrabajador() : null;
            Integer modeloPrevioId = previa.getModelo() != null
                    ? previa.getModelo().getIdModelo() : null;
            Integer etapaPreviaId = previa.getEtapa() != null ? previa.getEtapa().getIdEtapa() : null;
            if (Objects.equals(trabajadorPrevioId, idTrabajador)
                    && Objects.equals(modeloPrevioId, idModelo)
                    && previa.getModalidad().getIdModalidad().equals(idModalidad)
                    && Objects.equals(etapaPreviaId, idEtapa)) {
                previa.setEstado(false);
                previa.setFechaFin(inicio);
                tarifaRepo.save(previa);
            }
        }

        TarifaTrabajador nueva = new TarifaTrabajador();
        nueva.setTrabajador(trabajador);
        nueva.setModelo(modelo);
        nueva.setModalidad(modalidad);
        nueva.setEtapa(etapa);
        nueva.setMonto(monto);
        nueva.setFechaInicio(inicio);
        nueva.setEstado(true);
        nueva.setBaseCalculo(base);
        nueva.setTipoCantidadPago(tipo);
        nueva.setReglaFraccion(regla);
        nueva.setFrecuenciaPago(frecuencia);
        tarifaRepo.save(nueva);
    }

    @Transactional
    public void desactivarTarifa(Integer idTarifa) {
        TarifaTrabajador tarifa = tarifaRepo.findById(idTarifa)
                .orElseThrow(() -> new IllegalArgumentException("Tarifa no encontrada."));
        tarifa.setEstado(false);
        tarifa.setFechaFin(LocalDate.now());
        tarifaRepo.save(tarifa);
    }
}
