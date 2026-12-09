package com.vyro.app.repository;

import com.vyro.app.entity.LoteEtapa;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface LoteEtapaRepository extends JpaRepository<LoteEtapa, Long> {
    Optional<LoteEtapa> findFirstByLoteIdLoteAndEstadoOrderByIdLoteEtapaDesc(Integer idLote, String estado);
}