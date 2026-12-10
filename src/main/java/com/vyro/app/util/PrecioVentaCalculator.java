package com.vyro.app.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Normalizacion de precios de venta por par/docena y calculo de importes.
 */
public final class PrecioVentaCalculator {

    private PrecioVentaCalculator() {
    }

    public static BigDecimal precioPorPar(BigDecimal precio, String base) {
        if (precio == null) {
            return BigDecimal.ZERO;
        }
        if (CalculadoraConsumo.BASE_DOCENA.equals(CalculadoraConsumo.normalizarBase(base))) {
            return precio.divide(CalculadoraConsumo.PARES_POR_DOCENA,
                    CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        return precio.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public static BigDecimal precioPorDocena(BigDecimal precio, String base) {
        if (precio == null) {
            return BigDecimal.ZERO;
        }
        if (CalculadoraConsumo.BASE_DOCENA.equals(CalculadoraConsumo.normalizarBase(base))) {
            return precio.setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
        }
        return precio.multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    /**
     * Subtotal de linea. El precio por par se conserva con alta precision y el
     * redondeo monetario se hace al final de la linea.
     */
    public static BigDecimal subtotal(BigDecimal precioPorPar, int pares) {
        if (precioPorPar == null || pares <= 0) {
            return BigDecimal.ZERO.setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
        }
        return precioPorPar.multiply(BigDecimal.valueOf(pares))
                .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
    }

    public static BigDecimal docenasEquivalentes(int pares) {
        if (pares <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(pares)
                .divide(CalculadoraConsumo.PARES_POR_DOCENA, 2, RoundingMode.HALF_UP);
    }
}
