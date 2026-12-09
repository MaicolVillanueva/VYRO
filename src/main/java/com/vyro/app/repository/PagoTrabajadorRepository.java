package com.vyro.app.repository;

import com.vyro.app.entity.PagoTrabajador;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PagoTrabajadorRepository extends JpaRepository<PagoTrabajador, Long> {
    List<PagoTrabajador> findTop30ByOrderByFechaDesc();
    List<PagoTrabajador> findByLiquidacionTrabajadorIdTrabajadorOrderByFechaDesc(Integer idTrabajador);
}