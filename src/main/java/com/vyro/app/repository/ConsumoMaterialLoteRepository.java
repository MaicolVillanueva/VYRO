package com.vyro.app.repository;

import com.vyro.app.entity.ConsumoMaterialLote;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ConsumoMaterialLoteRepository extends JpaRepository<ConsumoMaterialLote, Long> {
    List<ConsumoMaterialLote> findByLoteIdLoteOrderByIdConsumoAsc(Integer idLote);

    boolean existsByMaterialIdMaterial(Integer idMaterial);

    @Query("SELECT c.idConsumo, c.material.idMaterial, c.lote.idLote FROM ConsumoMaterialLote c WHERE c.idConsumo IN :ids")
    List<Object[]> findInfoByIds(@Param("ids") List<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ConsumoMaterialLote c WHERE c.idConsumo = :id")
    Optional<ConsumoMaterialLote> findByIdForUpdate(@Param("id") Long id);
}
