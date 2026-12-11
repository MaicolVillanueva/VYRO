package com.vyro.app.repository;

import com.vyro.app.entity.RequerimientoMaterialOp;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequerimientoMaterialOpRepository extends JpaRepository<RequerimientoMaterialOp, Long> {
    void deleteByDetalleOpIdDetalleOp(Integer idDetalleOp);
    boolean existsByMaterialIdMaterial(Integer idMaterial);
}