package com.vyro.app.repository;

import com.vyro.app.entity.Venta;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface VentaRepository extends JpaRepository<Venta, Integer> {
    boolean existsByCodigo(String codigo);
    List<Venta> findByEstadoOrderByFechaDesc(String estado);
    List<Venta> findByClienteIdClienteAndEstadoOrderByFechaDesc(Integer idCliente, String estado);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Venta v WHERE v.idVenta = :id")
    Optional<Venta> findByIdForUpdate(@Param("id") Integer id);
}
