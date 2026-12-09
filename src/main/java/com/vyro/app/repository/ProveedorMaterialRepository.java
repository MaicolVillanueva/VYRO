package com.vyro.app.repository;

import com.vyro.app.entity.ProveedorMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ProveedorMaterialRepository extends JpaRepository<ProveedorMaterial, Integer> {
    Optional<ProveedorMaterial> findByProveedorIdProveedorAndMaterialIdMaterial(Integer idProveedor, Integer idMaterial);
    List<ProveedorMaterial> findByEstadoTrueOrderByProveedorRazonSocialAscMaterialNombreAsc();
}