package com.vyro.app.repository;

import com.vyro.app.entity.OrdenProduccion;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrdenProduccionRepository extends JpaRepository<OrdenProduccion, Integer> {

    @EntityGraph(attributePaths = {"pedido", "pedido.cliente", "usuario", "detalles", "detalles.variante",
            "detalles.variante.modelo", "detalles.variante.talla", "detalles.variante.color"})
    List<OrdenProduccion> findAllByOrderByFechaCreacionDesc();

    Optional<OrdenProduccion> findTopByOrderByIdOrdenProduccionDesc();

    @EntityGraph(attributePaths = {"pedido", "detalles", "detalles.variante", "detalles.variante.modelo",
            "detalles.variante.talla", "detalles.variante.color"})
    List<OrdenProduccion> findByPedidoIdPedidoAndEstadoInOrderByFechaCreacionDesc(
            Integer idPedido, List<String> estados);

    @EntityGraph(attributePaths = {"pedido", "detalles", "detalles.variante", "detalles.variante.modelo",
            "detalles.variante.talla", "detalles.variante.color"})
    List<OrdenProduccion> findByPedidoIdPedidoAndEstadoNotInOrderByFechaCreacionDesc(
            Integer idPedido, List<String> estados);

    @EntityGraph(attributePaths = {"pedido", "detalles", "detalles.variante", "detalles.variante.modelo",
            "detalles.variante.talla", "detalles.variante.color"})
    List<OrdenProduccion> findByEstadoNotInOrderByFechaCreacionDesc(List<String> estados);
}
