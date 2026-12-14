package com.vyro.app.repository;

import com.vyro.app.entity.RegistroTrabajo;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RegistroTrabajoRepository extends JpaRepository<RegistroTrabajo, Long> {

    @EntityGraph(attributePaths = {"trabajador", "modelo", "tarifa", "tarifa.modalidad", "tarifa.etapa", "etapa", "liquidacion", "avances"})
    List<RegistroTrabajo> findTop40ByOrderByFechaDesc();

    @EntityGraph(attributePaths = {"trabajador", "modelo", "tarifa", "tarifa.modalidad", "tarifa.etapa", "etapa", "liquidacion", "avances"})
    List<RegistroTrabajo> findByTrabajadorIdTrabajadorOrderByFechaDesc(Integer idTrabajador);

    @EntityGraph(attributePaths = {"etapa", "modelo"})
    List<RegistroTrabajo> findByModeloIdModeloOrderByFechaDesc(Integer idModelo);

    @EntityGraph(attributePaths = {"trabajador", "modelo", "tarifa", "tarifa.modalidad", "tarifa.etapa", "etapa", "liquidacion", "avances"})
    List<RegistroTrabajo> findByLiquidacionIsNullOrderByFechaDesc();

    @EntityGraph(attributePaths = {"trabajador", "modelo", "tarifa", "tarifa.modalidad", "tarifa.etapa", "etapa", "liquidacion", "avances"})
    List<RegistroTrabajo> findByTrabajadorIdTrabajadorAndLiquidacionIsNullAndFechaBetween(
            Integer idTrabajador, LocalDateTime inicio, LocalDateTime fin);

    List<RegistroTrabajo> findByLiquidacionIdLiquidacionOrderByFechaAsc(Integer idLiquidacion);

    @EntityGraph(attributePaths = {"trabajador", "modelo", "tarifa", "tarifa.modalidad", "tarifa.etapa", "etapa", "liquidacion", "avances"})
    Optional<RegistroTrabajo> findByClaveOrigen(String claveOrigen);
}
