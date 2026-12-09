package com.vyro.app.repository;

import com.vyro.app.entity.MovimientoProducto;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MovimientoProductoRepository extends JpaRepository<MovimientoProducto, Long> {
    List<MovimientoProducto> findTop20ByOrderByFechaDesc();
}