package com.vyro.app.repository;

import com.vyro.app.entity.PagoCliente;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PagoClienteRepository extends JpaRepository<PagoCliente, Long> {
    List<PagoCliente> findTop30ByOrderByFechaDesc();
}