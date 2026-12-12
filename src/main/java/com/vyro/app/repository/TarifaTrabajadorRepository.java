package com.vyro.app.repository;

import com.vyro.app.entity.TarifaTrabajador;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TarifaTrabajadorRepository extends JpaRepository<TarifaTrabajador, Integer> {
    @EntityGraph(attributePaths = {"trabajador", "modelo", "modalidad", "etapa"})
    List<TarifaTrabajador> findByEstadoTrueOrderByIdTarifaDesc();

    @EntityGraph(attributePaths = {"trabajador", "modelo", "modalidad", "etapa"})
    List<TarifaTrabajador> findAllByOrderByEstadoDescFechaInicioDesc();

    @EntityGraph(attributePaths = {"trabajador", "modelo", "modalidad", "etapa"})
    List<TarifaTrabajador> findByTrabajadorIdTrabajadorAndEstadoTrue(Integer idTrabajador);
}
