package com.vyro.app.repository;

import com.vyro.app.entity.RegistroTrabajo;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;

public interface RegistroTrabajoRepository extends JpaRepository<RegistroTrabajo, Long> {
    List<RegistroTrabajo> findTop40ByOrderByFechaDesc();
    List<RegistroTrabajo> findByTrabajadorIdTrabajadorOrderByFechaDesc(Integer idTrabajador);
    List<RegistroTrabajo> findByLiquidacionIsNullOrderByFechaDesc();
    List<RegistroTrabajo> findByTrabajadorIdTrabajadorAndLiquidacionIsNullAndFechaBetween(
            Integer idTrabajador, LocalDateTime inicio, LocalDateTime fin);
            List<RegistroTrabajo> findByLiquidacionIdLiquidacionOrderByFechaAsc(Integer idLiquidacion);
}