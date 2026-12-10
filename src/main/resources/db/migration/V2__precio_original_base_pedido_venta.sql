-- VYRO - Conserva el precio ingresado por par o docena en pedidos y ventas.
-- precio_unitario sigue siendo el precio normalizado por par.

ALTER TABLE detalle_pedido
    ADD COLUMN precio_original numeric(18,8),
    ADD COLUMN base_precio varchar(10);

UPDATE detalle_pedido
SET precio_original = precio_unitario
WHERE precio_original IS NULL;

UPDATE detalle_pedido
SET base_precio = 'PAR'
WHERE base_precio IS NULL;

ALTER TABLE detalle_pedido
    ALTER COLUMN precio_original SET NOT NULL,
    ALTER COLUMN base_precio SET NOT NULL;

ALTER TABLE detalle_venta
    ADD COLUMN precio_original numeric(18,8),
    ADD COLUMN base_precio varchar(10);

UPDATE detalle_venta
SET precio_original = precio_unitario
WHERE precio_original IS NULL;

UPDATE detalle_venta
SET base_precio = 'PAR'
WHERE base_precio IS NULL;

ALTER TABLE detalle_venta
    ALTER COLUMN precio_original SET NOT NULL,
    ALTER COLUMN base_precio SET NOT NULL;
