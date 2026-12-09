package com.vyro.app.repository;

import com.vyro.app.entity.InventarioMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InventarioMaterialRepository extends JpaRepository<InventarioMaterial, Integer> {
    Optional<InventarioMaterial> findByMaterialIdMaterial(Integer idMaterial);
    List<InventarioMaterial> findAllByOrderByMaterialNombreAsc();
}