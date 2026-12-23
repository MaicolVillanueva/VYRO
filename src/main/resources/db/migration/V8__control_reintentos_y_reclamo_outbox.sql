-- Control de propiedad y reintentos para outbox_reserva_stock.
-- No modifica V1-V7.

ALTER TABLE outbox_reserva_stock ADD COLUMN claim_token VARCHAR(36);
ALTER TABLE outbox_reserva_stock ADD COLUMN next_attempt_at TIMESTAMP;
ALTER TABLE outbox_reserva_stock ADD COLUMN updated_at TIMESTAMP;

UPDATE outbox_reserva_stock
SET next_attempt_at = COALESCE(created_at, CURRENT_TIMESTAMP),
    updated_at = COALESCE(processed_at, created_at, CURRENT_TIMESTAMP)
WHERE next_attempt_at IS NULL;

CREATE INDEX idx_outbox_reserva_estado_next_attempt
    ON outbox_reserva_stock (estado, next_attempt_at, created_at);
