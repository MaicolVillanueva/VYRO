package com.vyro.app.repository;

import com.vyro.app.entity.RecepcionCompra;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RecepcionCompraRepository extends JpaRepository<RecepcionCompra, Integer> {
    List<RecepcionCompra> findTop25ByOrderByFechaRecepcionDesc();
}