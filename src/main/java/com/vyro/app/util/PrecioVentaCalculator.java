package com.vyro.app.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Normalizacion de precios de venta por par/docena y calculo de importes.
 *
 * <p>Los subtotales de una misma referencia, base de precio y precio original
 * se calculan sobre el total del grupo y se reparten en centimos. De esta
 * forma una docena de S/ 85.00 distribuida en varias lineas suma exactamente
 * S/ 85.00, aunque cada linea individual no sea un multiplo exacto de un
 * centimo.</p>
 */
public final class PrecioVentaCalculator {

    private PrecioVentaCalculator() {
    }

    /** Linea minima necesaria para distribuir importes sin redondeos por linea. */
    public record LineaPrecio(String referencia, int pares, BigDecimal precioOriginal, String basePrecio) {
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

    /**
     * Calcula subtotales por linea agrupando por referencia, base de precio y
     * precio original. El total exacto del grupo se redondea una sola vez a
     * centimos y luego se reparte de forma determinista: primero se asigna la
     * parte entera proporcional a cada linea y los centimos restantes se
     * entregan a las primeras lineas del grupo.
     */
    public static List<BigDecimal> distribuirSubtotales(List<LineaPrecio> lineas) {
        if (lineas == null || lineas.isEmpty()) {
            return List.of();
        }
        BigDecimal[] resultado = new BigDecimal[lineas.size()];
        Map<String, List<Integer>> grupos = new LinkedHashMap<>();

        for (int i = 0; i < lineas.size(); i++) {
            LineaPrecio linea = lineas.get(i);
            if (linea == null || linea.pares() <= 0) {
                resultado[i] = BigDecimal.ZERO.setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
                continue;
            }
            String base = CalculadoraConsumo.normalizarBase(linea.basePrecio());
            String precio = (linea.precioOriginal() == null ? BigDecimal.ZERO : linea.precioOriginal())
                    .setScale(CalculadoraConsumo.ESCALA_COSTO, RoundingMode.HALF_UP)
                    .stripTrailingZeros()
                    .toPlainString();
            String clave = (linea.referencia() == null ? "" : linea.referencia())
                    + "|" + base + "|" + precio;
            grupos.computeIfAbsent(clave, k -> new ArrayList<>()).add(i);
        }

        for (List<Integer> indices : grupos.values()) {
            repartirGrupo(lineas, indices, resultado);
        }

        for (int i = 0; i < resultado.length; i++) {
            if (resultado[i] == null) {
                resultado[i] = BigDecimal.ZERO.setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);
            }
        }
        return Arrays.asList(resultado);
    }

    private static void repartirGrupo(List<LineaPrecio> lineas,
                                      List<Integer> indices,
                                      BigDecimal[] resultado) {
        int totalPares = 0;
        for (Integer indice : indices) {
            totalPares += lineas.get(indice).pares();
        }
        if (totalPares <= 0) {
            return;
        }

        LineaPrecio primera = lineas.get(indices.get(0));
        String base = CalculadoraConsumo.normalizarBase(primera.basePrecio());
        BigDecimal precio = primera.precioOriginal() == null ? BigDecimal.ZERO : primera.precioOriginal();

        BigDecimal totalExacto = CalculadoraConsumo.BASE_DOCENA.equals(base)
                ? precio.multiply(BigDecimal.valueOf(totalPares))
                        .divide(CalculadoraConsumo.PARES_POR_DOCENA,
                                CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP)
                : precio.multiply(BigDecimal.valueOf(totalPares))
                        .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.HALF_UP);

        long totalCentimos = totalExacto
                .movePointRight(CalculadoraConsumo.ESCALA_MONEDA)
                .longValueExact();

        long[] centimos = new long[indices.size()];
        long asignado = 0;
        for (int j = 0; j < indices.size(); j++) {
            int pares = lineas.get(indices.get(j)).pares();
            BigDecimal proporcion = BigDecimal.valueOf(totalCentimos)
                    .multiply(BigDecimal.valueOf(pares))
                    .divide(BigDecimal.valueOf(totalPares), 10, RoundingMode.HALF_UP);
            centimos[j] = proporcion.setScale(0, RoundingMode.FLOOR).longValueExact();
            asignado += centimos[j];
        }

        long restante = totalCentimos - asignado;
        for (int j = 0; j < restante; j++) {
            centimos[j % centimos.length]++;
        }

        for (int j = 0; j < indices.size(); j++) {
            resultado[indices.get(j)] = BigDecimal.valueOf(centimos[j])
                    .movePointLeft(CalculadoraConsumo.ESCALA_MONEDA)
                    .setScale(CalculadoraConsumo.ESCALA_MONEDA, RoundingMode.UNNECESSARY);
        }
    }
}
