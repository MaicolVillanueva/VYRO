package com.vyro.app.repository;

import com.vyro.app.entity.LoteProduccion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM LoteProduccion l WHERE l.idLote = :id")
    Optional<LoteProduccion> findByIdForUpdate(@Param("id") Integer id);
}
