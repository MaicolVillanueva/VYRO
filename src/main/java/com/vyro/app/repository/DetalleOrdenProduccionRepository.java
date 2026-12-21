package com.vyro.app.repository;

import com.vyro.app.entity.DetalleOrdenProduccion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface DetalleOrdenProduccionRepository extends JpaRepository<DetalleOrdenProduccion, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DetalleOrdenProduccion d WHERE d.idDetalleOp = :id")
    Optional<DetalleOrdenProduccion> findByIdForUpdate(@Param("id") Integer id);
}
