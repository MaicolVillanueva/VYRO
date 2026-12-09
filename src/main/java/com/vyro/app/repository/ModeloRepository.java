package com.vyro.app.repository;

import com.vyro.app.entity.Modelo;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ModeloRepository extends JpaRepository<Modelo, Integer> {
    boolean existsByCodigoIgnoreCase(String codigo);
    Optional<Modelo> findByCodigoIgnoreCase(String codigo);
    List<Modelo> findByEstadoTrueOrderByNombreAsc();
}