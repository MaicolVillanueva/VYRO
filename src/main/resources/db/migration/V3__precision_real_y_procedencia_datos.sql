-- VYRO - Precision real del consumo por lote y procedencia de datos historicos.
-- Los datos reconstruidos por V1 no deben confundirse con datos capturados
-- realmente por un responsable. Esta migracion conserva ambos y los distingue.

-- 1. El consumo real por lote usa la misma precision que el resto de cantidades.
ALTER TABLE consumo_material_lote
    ALTER COLUMN cantidad_real TYPE numeric(18,8) USING cantidad_real::numeric(18,8);

-- 2. Procedencia de los movimientos de material.
ALTER TABLE movimiento_material ADD COLUMN costo_estimado boolean NOT NULL DEFAULT false;
ALTER TABLE movimiento_material ADD COLUMN origen_datos varchar(20) NOT NULL DEFAULT 'REGISTRADO';

-- Los movimientos que ya existian cuando se aplico V1 recibieron un costo
-- reconstruido con el costo promedio vigente, no el costo real del momento.
UPDATE movimiento_material m
SET costo_estimado = true,
    origen_datos = 'MIGRADO'
WHERE m.fecha < COALESCE(
        (SELECT h.installed_on
           FROM flyway_schema_history h
          WHERE h.version = '1'
          ORDER BY h.installed_rank
          LIMIT 1),
        now());

-- 3. Procedencia de los consumos por lote.
ALTER TABLE consumo_material_lote ADD COLUMN confirmado_manual boolean NOT NULL DEFAULT false;
ALTER TABLE consumo_material_lote ADD COLUMN origen_datos varchar(20) NOT NULL DEFAULT 'REGISTRADO';

-- Un consumo con usuario de confirmacion fue validado por una persona.
UPDATE consumo_material_lote
SET confirmado_manual = (id_usuario_confirmacion IS NOT NULL);

-- Los consumos historicos que V1 reconstruyo (estado CONFIRMADO y
-- fecha_confirmacion = fecha_registro sin usuario) quedan como datos migrados.
UPDATE consumo_material_lote
SET origen_datos = 'MIGRADO',
    confirmado_manual = false
WHERE id_usuario_confirmacion IS NULL
  AND fecha_confirmacion IS NOT NULL
  AND fecha_registro < COALESCE(
        (SELECT h.installed_on
           FROM flyway_schema_history h
          WHERE h.version = '1'
          ORDER BY h.installed_rank
          LIMIT 1),
        now());
