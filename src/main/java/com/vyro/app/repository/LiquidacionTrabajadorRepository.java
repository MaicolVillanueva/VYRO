package com.vyro.app.repository;

import com.vyro.app.entity.LiquidacionTrabajador;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LiquidacionTrabajadorRepository extends JpaRepository<LiquidacionTrabajador, Integer> {
    List<LiquidacionTrabajador> findAllByOrderByFechaGeneracionDesc();
    List<LiquidacionTrabajador> findByTrabajadorIdTrabajadorOrderByFechaGeneracionDesc(Integer idTrabajador);
}