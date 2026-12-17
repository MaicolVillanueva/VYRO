package com.vyro.app.repository;

import com.vyro.app.entity.OrdenCompra;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface OrdenCompraRepository extends JpaRepository<OrdenCompra, Integer> {
    List<OrdenCompra> findAllByOrderByFechaOrdenDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrdenCompra o WHERE o.idOrdenCompra = :id")
    Optional<OrdenCompra> findByIdForUpdate(@Param("id") Integer id);

    Optional<OrdenCompra> findTopByOrderByIdOrdenCompraDesc();
}
