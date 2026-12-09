package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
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

    public TrabajadorService(AreaRepository areaRepo,
                             EtapaProduccionRepository etapaRepo,
                             ModalidadPagoRepository modalidadRepo,
                             TrabajadorRepository trabajadorRepo,
                             TarifaTrabajadorRepository tarifaRepo) {
        this.areaRepo = areaRepo;
        this.etapaRepo = etapaRepo;
        this.modalidadRepo = modalidadRepo;
        this.trabajadorRepo = trabajadorRepo;
        this.tarifaRepo = tarifaRepo;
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

    public List<Trabajador> listarTodos() {
        return trabajadorRepo.findAllByOrderByEstadoDescApellidosAscNombresAsc();
    }

    public List<Trabajador> listarActivos() {
        return trabajadorRepo.findByEstadoTrueOrderByApellidosAscNombresAsc();
    }

    public Optional<Trabajador> buscarPorId(Integer id) {
        return trabajadorRepo.findById(id);
    }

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
        if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto de la tarifa debe ser mayor a cero.");
        }

        Trabajador trabajador = trabajadorRepo.findById(idTrabajador)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));
        ModalidadPago modalidad = modalidadRepo.findById(idModalidad)
                .orElseThrow(() -> new IllegalArgumentException("Modalidad de pago no encontrada."));
        EtapaProduccion etapa = (idEtapa != null)
                ? etapaRepo.findById(idEtapa).orElseThrow(() -> new IllegalArgumentException("Etapa no encontrada."))
                : null;

        LocalDate inicio = (fechaInicio != null) ? fechaInicio : LocalDate.now();

        // Si ya tenía una tarifa activa con la misma modalidad y etapa, se cierra su vigencia para conservar historial
        List<TarifaTrabajador> activas = tarifaRepo.findByTrabajadorIdTrabajadorAndEstadoTrue(idTrabajador);
        for (TarifaTrabajador previa : activas) {
            Integer etapaPreviaId = previa.getEtapa() != null ? previa.getEtapa().getIdEtapa() : null;
            if (previa.getModalidad().getIdModalidad().equals(idModalidad)
                    && Objects.equals(etapaPreviaId, idEtapa)) {
                previa.setEstado(false);
                previa.setFechaFin(inicio);
                tarifaRepo.save(previa);
            }
        }

        TarifaTrabajador nueva = new TarifaTrabajador();
        nueva.setTrabajador(trabajador);
        nueva.setModalidad(modalidad);
        nueva.setEtapa(etapa);
        nueva.setMonto(monto);
        nueva.setFechaInicio(inicio);
        nueva.setEstado(true);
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