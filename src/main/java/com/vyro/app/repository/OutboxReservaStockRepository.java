package com.vyro.app.repository;

import com.vyro.app.entity.OutboxReservaStock;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OutboxReservaStockRepository extends JpaRepository<OutboxReservaStock, Long> {

    Optional<OutboxReservaStock> findByIdMovimientoProducto(Long idMovimientoProducto);

    @Query("SELECT o FROM OutboxReservaStock o " +
            "WHERE o.estado IN ('PENDIENTE','FALLIDO') " +
            "   OR (o.estado = 'EN_PROCESO' AND o.lockedAt < :umbral) " +
            "ORDER BY o.createdAt ASC, o.idOutbox ASC")
    List<OutboxReservaStock> findPendientes(@Param("umbral") LocalDateTime umbral, Pageable pageable);

    @Modifying(clearAutomatically = false, flushAutomatically = false)
    @Query("UPDATE OutboxReservaStock o SET o.estado='EN_PROCESO', o.lockedAt=:ahora, o.lockedBy=:worker, o.intentos=o.intentos+1 " +
            "WHERE o.idOutbox=:id AND (" +
            "   o.estado IN ('PENDIENTE','FALLIDO') " +
            "   OR (o.estado='EN_PROCESO' AND o.lockedAt < :umbral)" +
            ")")
    int reclamar(@Param("id") Long id,
                 @Param("ahora") LocalDateTime ahora,
                 @Param("worker") String worker,
                 @Param("umbral") LocalDateTime umbral);
}
