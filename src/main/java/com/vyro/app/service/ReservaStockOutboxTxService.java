package com.vyro.app.service;

import com.vyro.app.entity.OutboxReservaStock;
import com.vyro.app.repository.OutboxReservaStockRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class ReservaStockOutboxTxService {

    private static final Logger log = LoggerFactory.getLogger(ReservaStockOutboxTxService.class);
    static final int MAX_ERROR = 1000;

    private final OutboxReservaStockRepository repo;

    public ReservaStockOutboxTxService(OutboxReservaStockRepository repo) {
        this.repo = repo;
    }

    /** Se ejecuta dentro de la tx del ingreso para garantizar durabilidad. */
    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxReservaStock crearSiNoExiste(Long idMovimiento, Integer idVariante, String tipoMovimiento) {
        Optional<OutboxReservaStock> existente = repo.findByIdMovimientoProducto(idMovimiento);
        if (existente.isPresent()) {
            return existente.get();
        }
        OutboxReservaStock out = new OutboxReservaStock();
        out.setIdMovimientoProducto(idMovimiento);
        out.setIdVariante(idVariante);
        out.setTipoMovimiento(tipoMovimiento);
        out.setEstado(OutboxReservaStock.ESTADO_PENDIENTE);
        out.setIntentos(0);
        out.setCreatedAt(LocalDateTime.now());
        return repo.saveAndFlush(out);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OutboxReservaStock reclamar(Long outboxId, String worker) {
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime umbral = ahora.minusMinutes(5);
        int updated = repo.reclamar(outboxId, ahora, worker, umbral);
        if (updated != 1) {
            return null;
        }
        return repo.findById(outboxId).orElse(null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void marcarProcesado(Long outboxId) {
        OutboxReservaStock out = repo.findById(outboxId).orElse(null);
        if (out == null) return;
        out.setEstado(OutboxReservaStock.ESTADO_PROCESADO);
        out.setProcessedAt(LocalDateTime.now());
        out.setUltimoError(null);
        out.setLockedAt(null);
        out.setLockedBy(null);
        repo.save(out);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void marcarFallido(Long outboxId, String error) {
        OutboxReservaStock out = repo.findById(outboxId).orElse(null);
        if (out == null) return;
        out.setEstado(OutboxReservaStock.ESTADO_FALLIDO);
        out.setUltimoError(truncar(error));
        out.setLockedAt(null);
        out.setLockedBy(null);
        repo.save(out);
        log.error("Outbox {} marcado FALLIDO (movimiento={}, variante={}, intentos={}): {}",
                outboxId, out.getIdMovimientoProducto(), out.getIdVariante(), out.getIntentos(), out.getUltimoError());
    }

    @Transactional(readOnly = true)
    public Optional<OutboxReservaStock> findById(Long id) {
        return repo.findById(id);
    }

    private String truncar(String s) {
        if (s == null) return null;
        return s.length() > MAX_ERROR ? s.substring(0, MAX_ERROR) : s;
    }
}
