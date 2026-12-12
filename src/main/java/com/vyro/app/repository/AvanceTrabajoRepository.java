package com.vyro.app.repository;

import com.vyro.app.entity.AvanceTrabajo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AvanceTrabajoRepository extends JpaRepository<AvanceTrabajo, Long> {
    List<AvanceTrabajo> findByRegistroTrabajoIdRegistroTrabajoOrderByFechaAsc(Long idRegistroTrabajo);
}
