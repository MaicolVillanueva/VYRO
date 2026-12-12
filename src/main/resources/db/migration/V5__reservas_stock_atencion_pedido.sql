-- Reservas de producto terminado por detalle de pedido y estado de atención.
-- La reserva no descuenta stock físico: solo separa disponibilidad hasta la entrega.

ALTER TABLE pedido ADD COLUMN estado_atencion varchar(30);
ALTER TABLE pedido ADD COLUMN fecha_entrega_real timestamp;

CREATE TABLE reserva_stock_producto (
    id_reserva bigserial PRIMARY KEY,
    id_detalle_pedido integer NOT NULL,
    id_variante integer NOT NULL,
    cantidad integer NOT NULL,
    estado varchar(20) NOT NULL DEFAULT 'ACTIVA',
    fecha_creacion timestamp NOT NULL DEFAULT now(),
    fecha_actualizacion timestamp NOT NULL DEFAULT now(),
    fecha_liberacion timestamp,
    motivo_liberacion varchar(300),
    CONSTRAINT fk_reserva_detalle_pedido
        FOREIGN KEY (id_detalle_pedido) REFERENCES detalle_pedido(id_detalle_pedido),
    CONSTRAINT fk_reserva_variante
        FOREIGN KEY (id_variante) REFERENCES producto_variante(id_variante),
    CONSTRAINT ck_reserva_cantidad_positiva CHECK (cantidad > 0),
    CONSTRAINT ck_reserva_estado CHECK (estado IN ('ACTIVA', 'CONSUMIDA', 'LIBERADA'))
);

CREATE INDEX idx_reserva_detalle ON reserva_stock_producto(id_detalle_pedido);
CREATE INDEX idx_reserva_variante_estado ON reserva_stock_producto(id_variante, estado);

-- Una sola reserva activa por línea de pedido: las actualizaciones ajustan la
-- misma fila para evitar duplicar disponibilidad separada.
CREATE UNIQUE INDEX uk_reserva_activa_por_detalle
    ON reserva_stock_producto(id_detalle_pedido)
    WHERE estado = 'ACTIVA';
