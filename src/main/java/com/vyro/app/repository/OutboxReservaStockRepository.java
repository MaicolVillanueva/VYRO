package com.vyro.app.repository;

import com.vyro.app.entity.OutboxReservaStock;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OutboxReservaStockRepository extends JpaRepository<OutboxReservaStock, Long> {

    Optional<OutboxReservaStock> findByIdMovimientoProducto(Long idMovimientoProducto);

    @Query("SELECT o FROM OutboxReservaStock o " +
            "WHERE ((o.estado = 'PENDIENTE' OR (o.estado = 'FALLIDO' AND o.intentos < :maxIntentos)) " +
            "       AND (o.nextAttemptAt IS NULL OR o.nextAttemptAt <= :ahora)) " +
            "   OR (o.estado = 'EN_PROCESO' AND o.lockedAt < :umbral AND o.intentos < :maxIntentos) " +
            "ORDER BY o.createdAt ASC, o.idOutbox ASC")
    List<OutboxReservaStock> findPendientes(@Param("ahora") LocalDateTime ahora,
                                            @Param("umbral") LocalDateTime umbral,
                                            @Param("maxIntentos") int maxIntentos,
                                            Pageable pageable);

    @Query("SELECT o FROM OutboxReservaStock o " +
            "WHERE o.estado = 'EN_PROCESO' AND o.lockedAt < :umbral AND o.intentos >= :maxIntentos " +
            "ORDER BY o.createdAt ASC, o.idOutbox ASC")
    List<OutboxReservaStock> findAgotadosStale(@Param("umbral") LocalDateTime umbral,
                                               @Param("maxIntentos") int maxIntentos,
                                               Pageable pageable);

    @Modifying(clearAutomatically = false, flushAutomatically = false)
    @Query("UPDATE OutboxReservaStock o SET o.estado='EN_PROCESO', o.lockedAt=:ahora, o.lockedBy=:worker, " +
            "o.claimToken=:token, o.intentos=o.intentos+1, o.updatedAt=:ahora, o.nextAttemptAt=null " +
            "WHERE o.idOutbox=:id AND (" +
            "   ((o.estado='PENDIENTE' OR (o.estado='FALLIDO' AND o.intentos < :maxIntentos)) " +
            "     AND (o.nextAttemptAt IS NULL OR o.nextAttemptAt <= :ahora)) " +
            "   OR (o.estado='EN_PROCESO' AND o.lockedAt < :umbral AND o.intentos < :maxIntentos)" +
            ")")
    int reclamar(@Param("id") Long id,
                 @Param("ahora") LocalDateTime ahora,
                 @Param("worker") String worker,
                 @Param("token") String token,
                 @Param("umbral") LocalDateTime umbral,
                 @Param("maxIntentos") int maxIntentos);

    @Modifying(clearAutomatically = false, flushAutomatically = false)
    @Query("UPDATE OutboxReservaStock o SET o.estado='PROCESADO', o.processedAt=:ahora, o.updatedAt=:ahora, " +
            "o.ultimoError=null, o.lockedAt=null, o.lockedBy=null, o.claimToken=null, o.nextAttemptAt=null " +
            "WHERE o.idOutbox=:id AND o.estado='EN_PROCESO' AND o.claimToken=:token")
    int marcarProcesado(@Param("id") Long id, @Param("token") String token, @Param("ahora") LocalDateTime ahora);

    @Modifying(clearAutomatically = false, flushAutomatically = false)
    @Query("UPDATE OutboxReservaStock o SET o.estado='FALLIDO', o.updatedAt=:ahora, o.ultimoError=:error, " +
            "o.lockedAt=null, o.lockedBy=null, o.claimToken=null, o.nextAttemptAt=:nextAttemptAt " +
            "WHERE o.idOutbox=:id AND o.estado='EN_PROCESO' AND o.claimToken=:token")
    int marcarFallido(@Param("id") Long id, @Param("token") String token, @Param("ahora") LocalDateTime ahora,
                      @Param("error") String error, @Param("nextAttemptAt") LocalDateTime nextAttemptAt);

    @Modifying(clearAutomatically = false, flushAutomatically = false)
    @Query("UPDATE OutboxReservaStock o SET o.lockedAt=:ahora, o.updatedAt=:ahora " +
            "WHERE o.idOutbox=:id AND o.estado='EN_PROCESO' AND o.claimToken=:token")
    int renovarLease(@Param("id") Long id, @Param("token") String token, @Param("ahora") LocalDateTime ahora);

    @Query("SELECT COUNT(o) FROM OutboxReservaStock o WHERE o.idOutbox=:id AND o.estado='EN_PROCESO' AND o.claimToken=:token")
    long countPropietario(@Param("id") Long id, @Param("token") String token);

    /**
     * Bloquea la fila outbox para serializar reserva de pedidos con la propiedad del worker.
     * SELECT FOR UPDATE (nativo) para garantizar bloqueo real en PostgreSQL/H2.
     */
    @Query(value = "SELECT * FROM outbox_reserva_stock WHERE id_outbox=:id AND estado='EN_PROCESO' AND claim_token=:token FOR UPDATE",
            nativeQuery = true)
    Optional<OutboxReservaStock> findPropietarioForUpdate(@Param("id") Long id, @Param("token") String token);

    @Modifying(clearAutomatically = false, flushAutomatically = false)
    @Query("UPDATE OutboxReservaStock o SET o.estado='FALLIDO', o.updatedAt=:ahora, " +
            "o.ultimoError=:error, o.lockedAt=null, o.lockedBy=null, o.claimToken=null, o.nextAttemptAt=null " +
            "WHERE o.idOutbox=:id AND o.estado='EN_PROCESO' AND o.lockedAt < :umbral AND o.intentos >= :maxIntentos")
    int marcarAgotadoStale(@Param("id") Long id, @Param("ahora") LocalDateTime ahora,
                           @Param("umbral") LocalDateTime umbral, @Param("maxIntentos") int maxIntentos,
                           @Param("error") String error);
}
