package com.vyro.app.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calculo de costo promedio ponderado de inventario.
 */
public final class CostoPromedioCalculator {

    private CostoPromedioCalculator() {
    }

    public static BigDecimal calcular(BigDecimal stockAnterior,
                                      BigDecimal costoAnterior,
                                      BigDecimal cantidadEntrada,
                                      BigDecimal precioCompra) {
        BigDecimal stock = valor(stockAnterior);
        BigDecimal costo = valor(costoAnterior);
        BigDecimal entrada = valor(cantidadEntrada);
        BigDecimal precio = valor(precioCompra);

        if (entrada.compareTo(BigDecimal.ZERO) <= 0 || precio.compareTo(BigDecimal.ZERO) <= 0) {
            return costo.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }

        BigDecimal valorAnterior = stock.max(BigDecimal.ZERO).multiply(costo);
        BigDecimal valorEntrada = entrada.multiply(precio);
        BigDecimal cantidadTotal = stock.max(BigDecimal.ZERO).add(entrada);
        if (cantidadTotal.compareTo(BigDecimal.ZERO) <= 0) {
            return precio.setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        return valorAnterior.add(valorEntrada)
                .divide(cantidadTotal, CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    private static BigDecimal valor(BigDecimal numero) {
        return numero == null ? BigDecimal.ZERO : numero;
    }
}
