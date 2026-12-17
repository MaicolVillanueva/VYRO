package com.vyro.app.repository;

import com.vyro.app.entity.InventarioMaterial;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface InventarioMaterialRepository extends JpaRepository<InventarioMaterial, Integer> {
    Optional<InventarioMaterial> findByMaterialIdMaterial(Integer idMaterial);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT im FROM InventarioMaterial im WHERE im.material.idMaterial = :idMaterial")
    Optional<InventarioMaterial> findByMaterialIdMaterialForUpdate(@Param("idMaterial") Integer idMaterial);

    List<InventarioMaterial> findAllByOrderByMaterialNombreAsc();
}
