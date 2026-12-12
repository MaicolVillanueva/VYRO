package com.vyro.app.repository;

import com.vyro.app.entity.Pedido;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PedidoRepository extends JpaRepository<Pedido, Integer> {
    boolean existsByCodigo(String codigo);

    @EntityGraph(attributePaths = {"cliente", "usuario", "detalles", "detalles.variante",
            "detalles.variante.modelo", "detalles.variante.talla", "detalles.variante.color"})
    List<Pedido> findAllByOrderByFechaPedidoDesc();

    @EntityGraph(attributePaths = {"cliente", "usuario", "detalles", "detalles.variante",
            "detalles.variante.modelo", "detalles.variante.talla", "detalles.variante.color"})
    List<Pedido> findByClienteIdClienteOrderByFechaPedidoDesc(Integer idCliente);

    @EntityGraph(attributePaths = {"cliente", "usuario", "detalles", "detalles.variante",
            "detalles.variante.modelo", "detalles.variante.talla", "detalles.variante.color"})
    List<Pedido> findByEstadoNotInOrderByFechaPedidoAsc(List<String> estados);
}
