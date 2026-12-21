package com.vyro.app.repository;

import com.vyro.app.entity.LiquidacionTrabajador;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface LiquidacionTrabajadorRepository extends JpaRepository<LiquidacionTrabajador, Integer> {
    List<LiquidacionTrabajador> findAllByOrderByFechaGeneracionDesc();
    List<LiquidacionTrabajador> findByTrabajadorIdTrabajadorOrderByFechaGeneracionDesc(Integer idTrabajador);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM LiquidacionTrabajador l WHERE l.idLiquidacion = :id")
    Optional<LiquidacionTrabajador> findByIdForUpdate(@Param("id") Integer id);
}
