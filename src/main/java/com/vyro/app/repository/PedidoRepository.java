package com.vyro.app.repository;

import com.vyro.app.entity.Pedido;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PedidoRepository extends JpaRepository<Pedido, Integer> {
    boolean existsByCodigo(String codigo);
    List<Pedido> findAllByOrderByFechaPedidoDesc();
    List<Pedido> findByClienteIdClienteOrderByFechaPedidoDesc(Integer idCliente);
}