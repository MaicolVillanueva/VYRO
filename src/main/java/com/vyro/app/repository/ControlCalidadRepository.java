package com.vyro.app.repository;

import com.vyro.app.entity.ControlCalidad;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ControlCalidadRepository extends JpaRepository<ControlCalidad, Integer> {
    List<ControlCalidad> findTop30ByOrderByFechaDesc();
    boolean existsByLoteIdLote(Integer idLote);
}
