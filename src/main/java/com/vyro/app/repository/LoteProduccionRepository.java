package com.vyro.app.repository;

import com.vyro.app.entity.LoteProduccion;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LoteProduccionRepository extends JpaRepository<LoteProduccion, Integer> {

    @EntityGraph(attributePaths = {"detalleOp", "detalleOp.variante", "detalleOp.variante.modelo",
            "detalleOp.variante.talla", "detalleOp.variante.color", "detalleOp.ordenProduccion",
            "detalleOp.ordenProduccion.pedido", "detalleOp.ordenProduccion.usuario"})
    List<LoteProduccion> findAllByOrderByIdLoteDesc();

    @EntityGraph(attributePaths = {"detalleOp", "detalleOp.variante", "detalleOp.variante.modelo",
            "detalleOp.variante.talla", "detalleOp.variante.color", "detalleOp.ordenProduccion",
            "detalleOp.ordenProduccion.pedido", "detalleOp.ordenProduccion.usuario"})
    List<LoteProduccion> findByEstadoOrderByIdLoteDesc(String estado);

    @EntityGraph(attributePaths = {"detalleOp", "detalleOp.variante", "detalleOp.variante.modelo",
            "detalleOp.variante.talla", "detalleOp.variante.color", "detalleOp.ordenProduccion",
            "detalleOp.ordenProduccion.pedido", "detalleOp.ordenProduccion.usuario"})
    Optional<LoteProduccion> findTopByOrderByIdLoteDesc();
}