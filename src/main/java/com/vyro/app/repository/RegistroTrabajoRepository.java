package com.vyro.app.repository;

import com.vyro.app.entity.RegistroTrabajo;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * Registros de un mismo lote, trabajador, modelo y etapa. Incluye claves
     * antiguas que contenían la tarifa, para no perder el historial al migrar.
     */
    @EntityGraph(attributePaths = {"trabajador", "modelo", "tarifa", "tarifa.modalidad", "tarifa.etapa", "etapa", "liquidacion", "avances"})
    @Query("select r from RegistroTrabajo r " +
           "where r.idLote = :idLote and r.trabajador.idTrabajador = :idTrabajador " +
           "and coalesce(r.modelo.idModelo, -1) = coalesce(:idModelo, -1) " +
           "and coalesce(r.etapa.idEtapa, -1) = coalesce(:idEtapa, -1) " +
           "order by r.idRegistroTrabajo desc")
    List<RegistroTrabajo> findAvanceLote(@Param("idLote") Integer idLote,
                                         @Param("idTrabajador") Integer idTrabajador,
                                         @Param("idModelo") Integer idModelo,
                                         @Param("idEtapa") Integer idEtapa);
}
