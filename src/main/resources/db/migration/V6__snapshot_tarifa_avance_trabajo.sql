-- Snapshot de la tarifa utilizada en cada avance de trabajo.
-- Un cambio de tarifa en el mismo lote no debe volver a pagar cantidades ya
-- contabilizadas; el avance conserva la tarifa con la que se generó su delta.

ALTER TABLE registro_trabajo_avance ADD COLUMN id_tarifa integer;
ALTER TABLE registro_trabajo_avance ADD COLUMN tarifa_monto numeric(18,2) NOT NULL DEFAULT 0;
ALTER TABLE registro_trabajo_avance ADD COLUMN base_calculo varchar(10) NOT NULL DEFAULT 'PAR';
ALTER TABLE registro_trabajo_avance ADD COLUMN tipo_cantidad_pago varchar(20) NOT NULL DEFAULT 'TRABAJADOS';
ALTER TABLE registro_trabajo_avance ADD COLUMN regla_fraccion varchar(30) NOT NULL DEFAULT 'FRACCION_EXACTA';

ALTER TABLE registro_trabajo_avance
    ADD CONSTRAINT fk_avance_tarifa
    FOREIGN KEY (id_tarifa) REFERENCES tarifa_trabajador(id_tarifa);

-- Los deltas de calidad pueden ser negativos cuando un par se reclasifica
-- (por ejemplo, de reparable a aprobado). El importe pagado sí es acumulativo
-- y no puede ser negativo.
ALTER TABLE registro_trabajo_avance DROP CONSTRAINT IF EXISTS ck_avance_pares_no_negativos;

UPDATE registro_trabajo_avance a
SET id_tarifa = r.id_tarifa,
    tarifa_monto = r.tarifa_monto,
    base_calculo = r.base_calculo,
    tipo_cantidad_pago = r.tipo_cantidad_pago,
    regla_fraccion = r.regla_fraccion
FROM registro_trabajo r
WHERE r.id_registro_trabajo = a.id_registro_trabajo;

CREATE INDEX idx_avance_tarifa ON registro_trabajo_avance(id_tarifa);
