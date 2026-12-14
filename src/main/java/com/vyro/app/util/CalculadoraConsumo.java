package com.vyro.app.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calculos de consumo de materiales.
 *
 * Las cantidades se conservan con alta precision. Para evitar redondeos
 * prematuros, el requerimiento se calcula desde la cantidad original y su
 * base (PAR o DOCENA), no desde el consumo por par ya normalizado.
 */
public final class CalculadoraConsumo {

    public static final int ESCALA_CANTIDAD = 8;
    public static final int ESCALA_COSTO = 8;
    public static final int ESCALA_MONEDA = 2;
    public static final BigDecimal PARES_POR_DOCENA = BigDecimal.valueOf(12);
    public static final String BASE_PAR = "PAR";
    public static final String BASE_DOCENA = "DOCENA";

    private CalculadoraConsumo() {
    }

    public static String normalizarBase(String base) {
        return BASE_DOCENA.equalsIgnoreCase(base) ? BASE_DOCENA : BASE_PAR;
    }

    public static BigDecimal porPar(BigDecimal cantidadOriginal, String base) {
        if (cantidadOriginal == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal cantidad = cantidadOriginal.setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        if (BASE_DOCENA.equals(normalizarBase(base))) {
            return cantidad.divide(PARES_POR_DOCENA, ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        }
        return cantidad;
    }

    public static BigDecimal porDocena(BigDecimal cantidadOriginal, String base) {
        if (cantidadOriginal == null) {
            return BigDecimal.ZERO;
        }
        if (BASE_DOCENA.equals(normalizarBase(base))) {
            return cantidadOriginal.setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        }
        return cantidadOriginal.multiply(PARES_POR_DOCENA).setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
    }

    /**
     * Cantidad necesaria para una cantidad de pares, calculada sin redondear
     * primero el consumo por par.
     */
    public static BigDecimal requerido(BigDecimal cantidadOriginal, String base, int pares) {
        if (cantidadOriginal == null || pares <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal paresBd = BigDecimal.valueOf(pares);
        if (BASE_DOCENA.equals(normalizarBase(base))) {
            return cantidadOriginal.multiply(paresBd)
                    .divide(PARES_POR_DOCENA, ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        }
        return cantidadOriginal.multiply(paresBd).setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
    }

    public static int paresMaximos(BigDecimal stock, BigDecimal cantidadOriginal, String base) {
        if (stock == null || cantidadOriginal == null
                || stock.compareTo(BigDecimal.ZERO) <= 0
                || cantidadOriginal.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        if (BASE_DOCENA.equals(normalizarBase(base))) {
            // stock / (cantidadOriginal / 12) = stock * 12 / cantidadOriginal.
            // Se evita redondear primero el consumo por par.
            return stock.multiply(PARES_POR_DOCENA)
                    .divide(cantidadOriginal, 0, RoundingMode.FLOOR).intValue();
        }
        return stock.divide(cantidadOriginal, 0, RoundingMode.FLOOR).intValue();
    }

    public static int docenasCompletas(BigDecimal stock, BigDecimal cantidadOriginal, String base) {
        if (stock == null || cantidadOriginal == null
                || stock.compareTo(BigDecimal.ZERO) <= 0
                || cantidadOriginal.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        BigDecimal consumoDocena = porDocena(cantidadOriginal, base);
        if (consumoDocena.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        return stock.divide(consumoDocena, 0, RoundingMode.FLOOR).intValue();
    }

    public static BigDecimal sobranteTrasDocenas(BigDecimal stock,
                                                  BigDecimal cantidadOriginal,
                                                  String base,
                                                  int docenas) {
        if (stock == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal consumido = porDocena(cantidadOriginal, base)
                .multiply(BigDecimal.valueOf(Math.max(docenas, 0)));
        BigDecimal sobrante = stock.subtract(consumido);
        return sobrante.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : sobrante;
    }

    /** Variante para consumos ya normalizados por par (por ejemplo, por talla). */
    public static int paresMaximosConConsumoPorPar(BigDecimal stock, BigDecimal consumoPorPar) {
        if (stock == null || consumoPorPar == null
                || stock.compareTo(BigDecimal.ZERO) <= 0
                || consumoPorPar.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        return stock.divide(consumoPorPar, 0, RoundingMode.FLOOR).intValue();
    }

    /** Variante para consumos ya normalizados por par (por ejemplo, por talla). */
    public static int docenasCompletasConConsumoPorPar(BigDecimal stock, BigDecimal consumoPorPar) {
        if (consumoPorPar == null || consumoPorPar.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        BigDecimal consumoDocena = consumoPorPar.multiply(PARES_POR_DOCENA)
                .setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        return paresMaximosConConsumoPorPar(stock, consumoDocena);
    }

    /** Variante para consumos ya normalizados por par (por ejemplo, por talla). */
    public static BigDecimal sobranteTrasDocenasConConsumoPorPar(BigDecimal stock,
                                                                 BigDecimal consumoPorPar,
                                                                 int docenas) {
        if (stock == null || consumoPorPar == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal consumido = consumoPorPar.multiply(PARES_POR_DOCENA)
                .multiply(BigDecimal.valueOf(Math.max(docenas, 0)))
                .setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        BigDecimal sobrante = stock.subtract(consumido);
        return sobrante.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : sobrante;
    }

    public static BigDecimal costoPorPar(BigDecimal cantidadOriginal,
                                         String base,
                                         BigDecimal costoUnitario) {
        if (costoUnitario == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal costoTotal = cantidadOriginal.multiply(costoUnitario);
        if (BASE_DOCENA.equals(normalizarBase(base))) {
            return costoTotal.divide(PARES_POR_DOCENA, ESCALA_COSTO, RoundingMode.HALF_UP);
        }
        return costoTotal.setScale(ESCALA_COSTO, RoundingMode.HALF_UP);
    }

    public static BigDecimal costoPorDocena(BigDecimal cantidadOriginal,
                                            String base,
                                            BigDecimal costoUnitario) {
        if (costoUnitario == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal cantidadDocena = BASE_DOCENA.equals(normalizarBase(base))
                ? cantidadOriginal
                : cantidadOriginal.multiply(PARES_POR_DOCENA);
        return cantidadDocena.multiply(costoUnitario)
                .setScale(ESCALA_COSTO, RoundingMode.HALF_UP);
    }
}
