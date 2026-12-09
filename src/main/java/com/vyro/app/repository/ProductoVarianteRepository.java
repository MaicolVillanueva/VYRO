package com.vyro.app.repository;

import com.vyro.app.entity.ProductoVariante;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProductoVarianteRepository extends JpaRepository<ProductoVariante, Integer> {
    boolean existsByModeloIdModeloAndTallaIdTallaAndColorIdColor(Integer idModelo, Integer idTalla, Integer idColor);
    boolean existsByCodigoSkuIgnoreCase(String codigoSku);
    List<ProductoVariante> findByModeloIdModelo(Integer idModelo);
}