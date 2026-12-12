package com.vyro.app.repository;

import com.vyro.app.entity.FichaTecnica;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface FichaTecnicaRepository extends JpaRepository<FichaTecnica, Integer> {
    List<FichaTecnica> findAllByOrderByEstadoDescModeloNombreAscVersionDesc();
    List<FichaTecnica> findByEstadoTrueOrderByModeloNombreAsc();
    Optional<FichaTecnica> findFirstByModeloIdModeloAndEstadoTrueOrderByVersionDesc(Integer idModelo);
    Optional<FichaTecnica> findTopByModeloIdModeloOrderByVersionDesc(Integer idModelo);
    List<FichaTecnica> findByModeloIdModeloAndEstadoTrue(Integer idModelo);

    @Query("select count(d) from FichaTecnica f join f.detalles d where d.material.idMaterial = :idMaterial")
    long countDetallesByMaterial(@Param("idMaterial") Integer idMaterial);

    @Query("select distinct f.modelo.idModelo from FichaTecnica f where f.estado = true")
    List<Integer> findModelosConFichaActiva();
}