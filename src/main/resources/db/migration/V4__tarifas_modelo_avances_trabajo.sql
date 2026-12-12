-- Tarifas por modelo, reglas de fracción y avances acumulados de trabajo.
-- No se modifican las migraciones V1-V3; esta migración conserva los datos existentes.

-- Una tarifa puede ser específica de un trabajador y/o de un modelo.
ALTER TABLE tarifa_trabajador ALTER COLUMN id_trabajador DROP NOT NULL;
ALTER TABLE tarifa_trabajador ADD COLUMN id_modelo integer;
ALTER TABLE tarifa_trabajador ADD COLUMN base_calculo varchar(10) NOT NULL DEFAULT 'PAR';
ALTER TABLE tarifa_trabajador ADD COLUMN tipo_cantidad_pago varchar(20) NOT NULL DEFAULT 'TRABAJADOS';
ALTER TABLE tarifa_trabajador ADD COLUMN regla_fraccion varchar(30) NOT NULL DEFAULT 'FRACCION_EXACTA';
ALTER TABLE tarifa_trabajador ADD COLUMN frecuencia_pago varchar(20) NOT NULL DEFAULT 'SEGUN_LIQUIDACION';

ALTER TABLE tarifa_trabajador
    ADD CONSTRAINT fk_tarifa_trabajador_modelo
    FOREIGN KEY (id_modelo) REFERENCES modelo(id_modelo);

UPDATE tarifa_trabajador t
SET base_calculo = 'DOCENA'
FROM modalidad_pago m
WHERE m.id_modalidad = t.id_modalidad
  AND m.nombre = 'POR_DOCENA';

CREATE INDEX idx_tarifa_trabajador_modelo ON tarifa_trabajador(id_modelo);
CREATE INDEX idx_tarifa_trabajador_trabajador_estado ON tarifa_trabajador(id_trabajador, estado);

-- Snapshots y cantidades de calidad en cada registro de trabajo.
ALTER TABLE registro_trabajo ADD COLUMN id_modelo integer;
ALTER TABLE registro_trabajo ADD COLUMN modelo_codigo varchar(30);
ALTER TABLE registro_trabajo ADD COLUMN modelo_nombre varchar(100);
ALTER TABLE registro_trabajo ADD COLUMN pares_trabajados integer NOT NULL DEFAULT 0;
ALTER TABLE registro_trabajo ADD COLUMN pares_terminados integer NOT NULL DEFAULT 0;
ALTER TABLE registro_trabajo ADD COLUMN pares_aprobados integer NOT NULL DEFAULT 0;
ALTER TABLE registro_trabajo ADD COLUMN pares_rechazados integer NOT NULL DEFAULT 0;
ALTER TABLE registro_trabajo ADD COLUMN pares_reparables integer NOT NULL DEFAULT 0;
ALTER TABLE registro_trabajo ADD COLUMN cantidad_base numeric(18,8) NOT NULL DEFAULT 0;
ALTER TABLE registro_trabajo ADD COLUMN tarifa_monto numeric(18,2) NOT NULL DEFAULT 0;
ALTER TABLE registro_trabajo ADD COLUMN tarifa_modalidad varchar(50);
ALTER TABLE registro_trabajo ADD COLUMN base_calculo varchar(10) NOT NULL DEFAULT 'PAR';
ALTER TABLE registro_trabajo ADD COLUMN tipo_cantidad_pago varchar(20) NOT NULL DEFAULT 'TRABAJADOS';
ALTER TABLE registro_trabajo ADD COLUMN regla_fraccion varchar(30) NOT NULL DEFAULT 'FRACCION_EXACTA';
ALTER TABLE registro_trabajo ADD COLUMN clave_origen varchar(160);

ALTER TABLE registro_trabajo
    ADD CONSTRAINT fk_registro_trabajo_modelo
    FOREIGN KEY (id_modelo) REFERENCES modelo(id_modelo);

CREATE UNIQUE INDEX uk_registro_trabajo_clave_origen
    ON registro_trabajo(clave_origen)
    WHERE clave_origen IS NOT NULL;

CREATE INDEX idx_registro_trabajo_modelo ON registro_trabajo(id_modelo);
CREATE INDEX idx_registro_trabajo_trabajador_fecha ON registro_trabajo(id_trabajador, fecha);

-- Completar snapshots de registros históricos sin recalcular importes ya pagados.
UPDATE registro_trabajo r
SET cantidad_base = r.cantidad,
    tarifa_monto = t.monto,
    tarifa_modalidad = m.nombre,
    base_calculo = CASE WHEN m.nombre = 'POR_DOCENA' THEN 'DOCENA' ELSE 'PAR' END
FROM tarifa_trabajador t
JOIN modalidad_pago m ON m.id_modalidad = t.id_modalidad
WHERE t.id_tarifa = r.id_tarifa;

UPDATE registro_trabajo
SET pares_trabajados = CASE
        WHEN base_calculo = 'DOCENA' THEN ROUND(cantidad * 12)::integer
        ELSE ROUND(cantidad)::integer
    END,
    pares_terminados = CASE
        WHEN base_calculo = 'DOCENA' THEN ROUND(cantidad * 12)::integer
        ELSE ROUND(cantidad)::integer
    END,
    pares_aprobados = CASE
        WHEN base_calculo = 'DOCENA' THEN ROUND(cantidad * 12)::integer
        ELSE ROUND(cantidad)::integer
    END
WHERE pares_trabajados = 0;

-- Trazabilidad de cada avance parcial. El registro padre conserva el acumulado
-- y esta tabla guarda el delta que se fue generando en cada actualización.
CREATE TABLE registro_trabajo_avance (
    id_avance bigserial PRIMARY KEY,
    id_registro_trabajo bigint NOT NULL,
    fecha timestamp NOT NULL DEFAULT now(),
    pares_trabajados integer NOT NULL DEFAULT 0,
    pares_terminados integer NOT NULL DEFAULT 0,
    pares_aprobados integer NOT NULL DEFAULT 0,
    pares_rechazados integer NOT NULL DEFAULT 0,
    pares_reparables integer NOT NULL DEFAULT 0,
    cantidad_pago numeric(18,8) NOT NULL DEFAULT 0,
    monto_delta numeric(18,2) NOT NULL DEFAULT 0,
    observacion varchar(300),
    CONSTRAINT fk_avance_registro_trabajo
        FOREIGN KEY (id_registro_trabajo) REFERENCES registro_trabajo(id_registro_trabajo),
    CONSTRAINT ck_avance_pares_no_negativos CHECK (
        pares_trabajados >= 0 AND pares_terminados >= 0 AND pares_aprobados >= 0
        AND pares_rechazados >= 0 AND pares_reparables >= 0
    ),
    CONSTRAINT ck_avance_monto_no_negativo CHECK (monto_delta >= 0)
);

CREATE INDEX idx_registro_trabajo_avance_registro
    ON registro_trabajo_avance(id_registro_trabajo, fecha);

-- La frecuencia es informativa: no altera el periodo ni el cálculo liquidado.
ALTER TABLE liquidacion_trabajador
    ADD COLUMN frecuencia varchar(20) NOT NULL DEFAULT 'SEGUN_LIQUIDACION';
