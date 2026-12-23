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
import java.util.UUID;

@Service
public class ReservaStockOutboxTxService {

    private static final Logger log = LoggerFactory.getLogger(ReservaStockOutboxTxService.class);
    static final int MAX_ERROR = 1000;
    static final int MAX_INTENTOS = 5;
    static final int LEASE_MINUTOS = 5;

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
        LocalDateTime ahora = LocalDateTime.now();
        OutboxReservaStock out = new OutboxReservaStock();
        out.setIdMovimientoProducto(idMovimiento);
        out.setIdVariante(idVariante);
        out.setTipoMovimiento(tipoMovimiento);
        out.setEstado(OutboxReservaStock.ESTADO_PENDIENTE);
        out.setIntentos(0);
        out.setCreatedAt(ahora);
        out.setUpdatedAt(ahora);
        out.setNextAttemptAt(ahora);
        return repo.saveAndFlush(out);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OutboxReservaStock reclamar(Long outboxId, String worker) {
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime umbral = ahora.minusMinutes(LEASE_MINUTOS);
        String token = UUID.randomUUID().toString();
        int updated = repo.reclamar(outboxId, ahora, worker, token, umbral, MAX_INTENTOS);
        if (updated != 1) {
            return null;
        }
        OutboxReservaStock claimed = repo.findById(outboxId).orElse(null);
        if (claimed != null) {
            log.info("Outbox reclamado: id={}, movimiento={}, variante={}, intento={}, token={}, worker={}",
                    claimed.getIdOutbox(), claimed.getIdMovimientoProducto(), claimed.getIdVariante(),
                    claimed.getIntentos(), claimed.getClaimToken(), worker);
        }
        return claimed;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean marcarProcesado(Long outboxId, String claimToken) {
        LocalDateTime ahora = LocalDateTime.now();
        int updated = repo.marcarProcesado(outboxId, claimToken, ahora);
        if (updated != 1) {
            log.warn("No se marco PROCESADO outbox {}: propiedad perdida o estado no elegible (token={})", outboxId, claimToken);
            return false;
        }
        log.info("Outbox procesado: id={}, token={}", outboxId, claimToken);
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean marcarFallido(Long outboxId, String claimToken, String error) {
        OutboxReservaStock actual = repo.findById(outboxId).orElse(null);
        if (actual == null) {
            log.warn("No se marco FALLIDO outbox {}: no existe (token={})", outboxId, claimToken);
            return false;
        }
        int intentos = actual.getIntentos() == null ? 0 : actual.getIntentos();
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime nextAttemptAt = calcularNextAttempt(intentos, ahora);
        String errorTruncado = truncar(error);
        int updated = repo.marcarFallido(outboxId, claimToken, ahora, errorTruncado, nextAttemptAt);
        if (updated != 1) {
            log.warn("No se marco FALLIDO outbox {}: propiedad perdida o estado no elegible (token={}, intentos={})",
                    outboxId, claimToken, intentos);
            return false;
        }
        if (nextAttemptAt == null) {
            log.error("Outbox agotado (requiere intervencion): id={}, movimiento={}, variante={}, intentos={}, ultimoError={}",
                    outboxId, actual.getIdMovimientoProducto(), actual.getIdVariante(), intentos, errorTruncado);
        } else {
            log.warn("Outbox fallido reintentable: id={}, movimiento={}, variante={}, intentos={}, nextAttemptAt={}, ultimoError={}",
                    outboxId, actual.getIdMovimientoProducto(), actual.getIdVariante(), intentos, nextAttemptAt, errorTruncado);
        }
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean renovarLease(Long outboxId, String claimToken) {
        LocalDateTime ahora = LocalDateTime.now();
        int updated = repo.renovarLease(outboxId, claimToken, ahora);
        if (updated != 1) {
            log.warn("No se renovo lease outbox {}: propiedad perdida o estado no elegible (token={})", outboxId, claimToken);
            return false;
        }
        return true;
    }

    /** Verificacion de propiedad (lectura) para usar dentro de tx de procesamiento. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void assertPropiedad(Long outboxId, String claimToken) {
        if (claimToken == null || outboxId == null || repo.countPropietario(outboxId, claimToken) != 1) {
            throw new IllegalStateException("Propiedad de outbox perdida (outboxId=" + outboxId + ", token=" + claimToken + ")");
        }
    }

    @Transactional(readOnly = true)
    public boolean esPropietario(Long outboxId, String claimToken) {
        return claimToken != null && outboxId != null && repo.countPropietario(outboxId, claimToken) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean marcarAgotadoStale(Long outboxId) {
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime umbral = ahora.minusMinutes(LEASE_MINUTOS);
        int updated = repo.marcarAgotadoStale(outboxId, ahora, umbral, MAX_INTENTOS,
                "Lease vencido con intentos agotados; requiere intervencion manual");
        if (updated == 1) {
            log.error("Outbox agotado/stale movido a FALLIDO terminal: id={}, requiere intervencion", outboxId);
            return true;
        }
        return false;
    }

    @Transactional(readOnly = true)
    public Optional<OutboxReservaStock> findById(Long id) {
        return repo.findById(id);
    }

    LocalDateTime calcularNextAttempt(int intentos, LocalDateTime ahora) {
        // intentos ya fue incrementado al reclamar. 1->1m,2->2m,3->4m,4->8m,5+->agotado
        if (intentos >= MAX_INTENTOS) return null;
        long minutos = switch (intentos) {
            case 1 -> 1L;
            case 2 -> 2L;
            case 3 -> 4L;
            case 4 -> 8L;
            default -> 8L;
        };
        return ahora.plusMinutes(minutos);
    }

    private String truncar(String s) {
        if (s == null) return null;
        return s.length() > MAX_ERROR ? s.substring(0, MAX_ERROR) : s;
    }
}
