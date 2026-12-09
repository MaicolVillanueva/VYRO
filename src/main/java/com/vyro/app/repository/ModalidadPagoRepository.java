package com.vyro.app.repository;

import com.vyro.app.entity.ModalidadPago;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ModalidadPagoRepository extends JpaRepository<ModalidadPago, Integer> {
    List<ModalidadPago> findByEstadoTrueOrderByIdModalidadAsc();
}