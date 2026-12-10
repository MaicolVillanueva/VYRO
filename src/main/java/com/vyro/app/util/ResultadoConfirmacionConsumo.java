package com.vyro.app.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Resultado de comparar lo entregado a produccion con el consumo real.
 *
 * devolucion: material que vuelve al almacen.
 * adicional: material extra que debe salir del almacen.
 * costoTotal: costo del material realmente consumido, incluida la merma.
 */
public record ResultadoConfirmacionConsumo(BigDecimal devolucion,
                                           BigDecimal adicional,
                                           BigDecimal costoTotal) {

    public static ResultadoConfirmacionConsumo calcular(BigDecimal entregada,
                                                        BigDecimal real,
                                                        BigDecimal merma,
                                                        BigDecimal costoUnitario) {
        BigDecimal entregado = valor(entregada);
        BigDecimal consumido = valor(real).add(valor(merma));
        BigDecimal diferencia = consumido.subtract(entregado);

        BigDecimal devolucion = diferencia.compareTo(BigDecimal.ZERO) < 0
                ? diferencia.abs().setScale(CalculadoraConsumo.ESCALA_CANTIDAD, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(CalculadoraConsumo.ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        BigDecimal adicional = diferencia.compareTo(BigDecimal.ZERO) > 0
                ? diferencia.setScale(CalculadoraConsumo.ESCALA_CANTIDAD, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(CalculadoraConsumo.ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        BigDecimal costo = consumido.multiply(valor(costoUnitario))
                .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
        return new ResultadoConfirmacionConsumo(devolucion, adicional, costo);
    }

    private static BigDecimal valor(BigDecimal numero) {
        return numero == null ? BigDecimal.ZERO : numero;
    }
}
