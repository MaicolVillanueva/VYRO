package com.vyro.app.repository;

import com.vyro.app.entity.OrdenCompra;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface OrdenCompraRepository extends JpaRepository<OrdenCompra, Integer> {
    List<OrdenCompra> findAllByOrderByFechaOrdenDesc();
    Optional<OrdenCompra> findTopByOrderByIdOrdenCompraDesc();
}