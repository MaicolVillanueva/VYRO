package com.vyro.app.repository;

import com.vyro.app.entity.Proveedor;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ProveedorRepository extends JpaRepository<Proveedor, Integer> {
    Optional<Proveedor> findByRuc(String ruc);
    List<Proveedor> findByEstadoTrueOrderByRazonSocialAsc();
    List<Proveedor> findAllByOrderByEstadoDescRazonSocialAsc();
}