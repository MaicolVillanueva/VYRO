package com.vyro.app.repository;

import com.vyro.app.entity.EtapaProduccion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EtapaProduccionRepository extends JpaRepository<EtapaProduccion, Integer> {
    List<EtapaProduccion> findByEstadoTrueOrderByOrdenAsc();
}