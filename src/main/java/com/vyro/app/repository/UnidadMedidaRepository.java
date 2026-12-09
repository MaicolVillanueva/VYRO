package com.vyro.app.repository;

import com.vyro.app.entity.UnidadMedida;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UnidadMedidaRepository extends JpaRepository<UnidadMedida, Integer> {
    List<UnidadMedida> findByEstadoTrueOrderByNombreAsc();
}