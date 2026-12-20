package com.vyro.app.repository;

import com.vyro.app.entity.Material;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface MaterialRepository extends JpaRepository<Material, Integer> {
    boolean existsByCodigoIgnoreCase(String codigo);
    Optional<Material> findByCodigoIgnoreCase(String codigo);
    List<Material> findByEstadoTrueOrderByNombreAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Material m WHERE m.idMaterial = :id")
    Optional<Material> findByIdForUpdate(@Param("id") Integer id);
}