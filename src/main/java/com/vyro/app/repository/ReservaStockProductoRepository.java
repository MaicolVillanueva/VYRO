package com.vyro.app.repository;

import com.vyro.app.entity.ReservaStockProducto;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReservaStockProductoRepository extends JpaRepository<ReservaStockProducto, Long> {

    @EntityGraph(attributePaths = {"detallePedido", "detallePedido.pedido", "variante", "variante.modelo", "variante.talla", "variante.color"})
    List<ReservaStockProducto> findByEstadoOrderByIdReservaAsc(String estado);

    @EntityGraph(attributePaths = {"detallePedido", "variante", "variante.modelo", "variante.talla", "variante.color"})
    Optional<ReservaStockProducto> findFirstByDetallePedidoIdDetallePedidoAndEstadoOrderByIdReservaDesc(
            Integer idDetallePedido, String estado);

    @EntityGraph(attributePaths = {"detallePedido", "variante"})
    List<ReservaStockProducto> findByDetallePedidoIdDetallePedidoAndEstadoOrderByIdReservaAsc(
            Integer idDetallePedido, String estado);

    @EntityGraph(attributePaths = {"detallePedido", "variante"})
    List<ReservaStockProducto> findByDetallePedidoPedidoIdPedidoAndEstadoOrderByIdReservaAsc(
            Integer idPedido, String estado);

    @Query("select coalesce(sum(r.cantidad), 0) from ReservaStockProducto r " +
           "where r.variante.idVariante = :idVariante and r.estado = 'ACTIVA'")
    Integer sumCantidadActivaPorVariante(@Param("idVariante") Integer idVariante);

    @Query("select coalesce(sum(r.cantidad), 0) from ReservaStockProducto r " +
           "where r.variante.idVariante = :idVariante and r.estado = 'ACTIVA' " +
           "and (:idPedido is null or r.detallePedido.pedido.idPedido <> :idPedido)")
    Integer sumCantidadActivaPorVarianteExcluyendoPedido(@Param("idVariante") Integer idVariante,
                                                         @Param("idPedido") Integer idPedido);

    @Query("select r.variante.idVariante, coalesce(sum(r.cantidad), 0) from ReservaStockProducto r " +
           "where r.estado = 'ACTIVA' group by r.variante.idVariante")
    List<Object[]> sumCantidadActivaAgrupadaPorVariante();

    @Query("select coalesce(sum(r.cantidad), 0) from ReservaStockProducto r " +
           "where r.detallePedido.idDetallePedido = :idDetallePedido and r.estado = 'ACTIVA'")
    Integer sumCantidadActivaPorDetalle(@Param("idDetallePedido") Integer idDetallePedido);

    @Query("select count(r) from ReservaStockProducto r " +
           "where r.detallePedido.idDetallePedido = :idDetallePedido and r.estado = 'ACTIVA'")
    long countActivasPorDetalle(@Param("idDetallePedido") Integer idDetallePedido);
}
