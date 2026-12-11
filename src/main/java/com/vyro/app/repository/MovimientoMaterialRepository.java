package com.vyro.app.repository;

import com.vyro.app.entity.MovimientoMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MovimientoMaterialRepository extends JpaRepository<MovimientoMaterial, Long> {
    List<MovimientoMaterial> findTop30ByOrderByFechaDesc();
    boolean existsByMaterialIdMaterial(Integer idMaterial);
}