package com.vyro.app.repository;

import com.vyro.app.entity.ConsumoFichaTalla;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConsumoFichaTallaRepository extends JpaRepository<ConsumoFichaTalla, Integer> {
    List<ConsumoFichaTalla> findByDetalleFichaIdDetalleFicha(Integer idDetalleFicha);
    void deleteByDetalleFichaIdDetalleFichaAndTallaIdTalla(Integer idDetalleFicha, Integer idTalla);
}
