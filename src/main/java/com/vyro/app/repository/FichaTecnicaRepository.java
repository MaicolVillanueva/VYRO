package com.vyro.app.repository;

import com.vyro.app.entity.FichaTecnica;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface FichaTecnicaRepository extends JpaRepository<FichaTecnica, Integer> {
    List<FichaTecnica> findAllByOrderByEstadoDescModeloNombreAscVersionDesc();
    List<FichaTecnica> findByEstadoTrueOrderByModeloNombreAsc();
    Optional<FichaTecnica> findFirstByModeloIdModeloAndEstadoTrueOrderByVersionDesc(Integer idModelo);
    Optional<FichaTecnica> findTopByModeloIdModeloOrderByVersionDesc(Integer idModelo);
    List<FichaTecnica> findByModeloIdModeloAndEstadoTrue(Integer idModelo);
}