package com.vyro.app.repository;

import com.vyro.app.entity.InventarioProducto;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventarioProductoRepository extends JpaRepository<InventarioProducto, Integer> {
    Optional<InventarioProducto> findByVarianteIdVariante(Integer idVariante);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InventarioProducto i where i.variante.idVariante = :idVariante")
    Optional<InventarioProducto> findByVarianteIdVarianteForUpdate(@Param("idVariante") Integer idVariante);

    List<InventarioProducto> findAllByOrderByVarianteModeloNombreAscVarianteTallaOrdenAsc();
}
