package com.vyro.app.repository;

import com.vyro.app.entity.TipoDefecto;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TipoDefectoRepository extends JpaRepository<TipoDefecto, Integer> {
    List<TipoDefecto> findByEstadoTrueOrderByNombreAsc();
}