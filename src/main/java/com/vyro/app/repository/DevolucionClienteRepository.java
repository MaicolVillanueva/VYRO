package com.vyro.app.repository;

import com.vyro.app.entity.DevolucionCliente;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DevolucionClienteRepository extends JpaRepository<DevolucionCliente, Integer> {
    boolean existsByCodigo(String codigo);
    List<DevolucionCliente> findAllByOrderByFechaDesc();
    List<DevolucionCliente> findByVentaIdVentaOrderByFechaDesc(Integer idVenta);
}