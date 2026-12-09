package com.vyro.app.repository;

import com.vyro.app.entity.MetaVenta;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MetaVentaRepository extends JpaRepository<MetaVenta, Integer> {
    Optional<MetaVenta> findByAnioAndMes(Integer anio, Integer mes);
    List<MetaVenta> findAllByOrderByAnioDescMesDesc();
}