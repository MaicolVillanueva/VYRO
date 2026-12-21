package com.vyro.app.repository;

import com.vyro.app.entity.Pedido;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pedido p WHERE p.idPedido = :id")
    Optional<Pedido> findByIdForUpdate(@Param("id") Integer id);
}
