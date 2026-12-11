package com.vyro.app.repository;

import com.vyro.app.entity.ConsumoMaterialLote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConsumoMaterialLoteRepository extends JpaRepository<ConsumoMaterialLote, Long> {
    List<ConsumoMaterialLote> findByLoteIdLoteOrderByIdConsumoAsc(Integer idLote);
    boolean existsByMaterialIdMaterial(Integer idMaterial);
}
