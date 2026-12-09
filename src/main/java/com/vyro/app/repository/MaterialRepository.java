package com.vyro.app.repository;

import com.vyro.app.entity.Material;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MaterialRepository extends JpaRepository<Material, Integer> {
    boolean existsByCodigoIgnoreCase(String codigo);
    Optional<Material> findByCodigoIgnoreCase(String codigo);
    List<Material> findByEstadoTrueOrderByNombreAsc();
}