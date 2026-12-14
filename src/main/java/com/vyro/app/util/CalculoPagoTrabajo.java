package com.vyro.app.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cálculo central de pagos de mano de obra.
 *
 * <p>La tarifa se conserva como un precio por par o por docena. Las cantidades
 * se calculan con ocho decimales y el importe recién se redondea a dos
 * decimales al final, para no acumular diferencias por redondeos previos.</p>
 */
public final class CalculoPagoTrabajo {

    public static final String BASE_PAR = "PAR";
    public static final String BASE_DOCENA = "DOCENA";

    public static final String TIPO_TRABAJADOS = "TRABAJADOS";
    public static final String TIPO_TERMINADOS = "TERMINADOS";
    public static final String TIPO_APROBADOS = "APROBADOS";

    public static final String REGLA_FRACCION_EXACTA = "FRACCION_EXACTA";
    public static final String REGLA_DOCENA_COMPLETA = "DOCENA_COMPLETA";
    public static final String REGLA_SOLO_DOCENA_COMPLETA = "SOLO_DOCENA_COMPLETA";
    public static final String REGLA_SOLO_PAR_COMPLETO = "SOLO_PAR_COMPLETO";
    public static final String REGLA_REDONDEAR_ARRIBA = "REDONDEAR_ARRIBA";

    public static final int ESCALA_CANTIDAD = CalculadoraConsumo.ESCALA_CANTIDAD;
    public static final int ESCALA_MONEDA = CalculadoraConsumo.ESCALA_MONEDA;

    private CalculoPagoTrabajo() {
    }

    public static String normalizarBase(String base) {
        return BASE_DOCENA.equalsIgnoreCase(base) ? BASE_DOCENA : BASE_PAR;
    }

    public static String normalizarTipoCantidad(String tipo) {
        if (TIPO_TERMINADOS.equalsIgnoreCase(tipo)) {
            return TIPO_TERMINADOS;
        }
        if (TIPO_APROBADOS.equalsIgnoreCase(tipo)) {
            return TIPO_APROBADOS;
        }
        return TIPO_TRABAJADOS;
    }

    public static String normalizarRegla(String regla) {
        if (REGLA_SOLO_DOCENA_COMPLETA.equalsIgnoreCase(regla)
                || REGLA_DOCENA_COMPLETA.equalsIgnoreCase(regla)) {
            return REGLA_SOLO_DOCENA_COMPLETA;
        }
        if (REGLA_SOLO_PAR_COMPLETO.equalsIgnoreCase(regla)) {
            return REGLA_SOLO_PAR_COMPLETO;
        }
        if (REGLA_REDONDEAR_ARRIBA.equalsIgnoreCase(regla)) {
            return REGLA_REDONDEAR_ARRIBA;
        }
        return REGLA_FRACCION_EXACTA;
    }

    /**
     * Convierte una tarifa expresada por docena a su equivalente por par.
     * Se conservan ocho decimales para no introducir diferencias antes del
     * cálculo final del importe.
     */
    public static BigDecimal montoPorPar(BigDecimal monto, String baseCalculo) {
        if (monto == null) {
            return BigDecimal.ZERO;
        }
        if (BASE_DOCENA.equals(normalizarBase(baseCalculo))) {
            return monto.divide(CalculadoraConsumo.PARES_POR_DOCENA, ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        }
        return monto.setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
    }

    /**
     * Convierte una tarifa expresada por par a su equivalente por docena.
     */
    public static BigDecimal montoPorDocena(BigDecimal monto, String baseCalculo) {
        if (monto == null) {
            return BigDecimal.ZERO;
        }
        if (BASE_DOCENA.equals(normalizarBase(baseCalculo))) {
            return monto.setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        }
        return monto.multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                .setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
    }

    /**
     * Convierte pares a la unidad de la tarifa. Para docena usa una fracción
     * exacta con ocho decimales; no redondea a docenas antes de aplicar la
     * regla configurada.
     */
    public static BigDecimal cantidadEnBase(int pares, String baseCalculo) {
        int paresSeguros = Math.max(pares, 0);
        if (BASE_DOCENA.equals(normalizarBase(baseCalculo))) {
            return BigDecimal.valueOf(paresSeguros)
                    .divide(CalculadoraConsumo.PARES_POR_DOCENA, ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(paresSeguros).setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
    }

    public static Resultado calcular(int paresTrabajados,
                                     int paresTerminados,
                                     int paresAprobados,
                                     int paresRechazados,
                                     int paresReparables,
                                     BigDecimal tarifa,
                                     String baseCalculo,
                                     String tipoCantidadPago,
                                     String reglaFraccion) {
        validarNoNegativo("pares trabajados", paresTrabajados);
        validarNoNegativo("pares terminados", paresTerminados);
        validarNoNegativo("pares aprobados", paresAprobados);
        validarNoNegativo("pares rechazados", paresRechazados);
        validarNoNegativo("pares reparables", paresReparables);

        BigDecimal tarifaSegura = tarifa == null ? BigDecimal.ZERO : tarifa;
        if (tarifaSegura.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("La tarifa no puede ser negativa.");
        }

        String base = normalizarBase(baseCalculo);
        String tipo = normalizarTipoCantidad(tipoCantidadPago);
        String regla = normalizarRegla(reglaFraccion);

        int paresConsiderados = switch (tipo) {
            case TIPO_APROBADOS -> paresAprobados;
            case TIPO_TERMINADOS -> paresTerminados;
            default -> paresTrabajados;
        };

        BigDecimal cantidadExacta = cantidadEnBase(paresConsiderados, base);
        BigDecimal cantidadPagada = aplicarRegla(cantidadExacta, regla);
        BigDecimal monto = cantidadPagada.multiply(tarifaSegura)
                .setScale(ESCALA_MONEDA, RoundingMode.HALF_UP);

        int paresPagados = BASE_DOCENA.equals(base)
                ? cantidadPagada.multiply(CalculadoraConsumo.PARES_POR_DOCENA)
                    .setScale(0, RoundingMode.HALF_UP).intValue()
                : cantidadPagada.setScale(0, RoundingMode.HALF_UP).intValue();
        paresPagados = Math.min(paresPagados, paresConsiderados);

        return new Resultado(
                paresTrabajados,
                paresTerminados,
                paresAprobados,
                paresRechazados,
                paresReparables,
                paresConsiderados,
                cantidadExacta,
                cantidadPagada,
                tarifaSegura,
                base,
                tipo,
                regla,
                monto,
                paresPagados,
                Math.max(paresConsiderados - paresPagados, 0)
        );
    }

    private static BigDecimal aplicarRegla(BigDecimal cantidadExacta, String regla) {
        if (REGLA_SOLO_DOCENA_COMPLETA.equals(regla)) {
            return cantidadExacta.setScale(0, RoundingMode.FLOOR);
        }
        if (REGLA_SOLO_PAR_COMPLETO.equals(regla)) {
            // Los pares son enteros. Si la tarifa está en docenas, la fracción
            // 10/12 representa exactamente 10 pares completos y sí se paga.
            return cantidadExacta.setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
        }
        if (REGLA_REDONDEAR_ARRIBA.equals(regla)) {
            return cantidadExacta.setScale(0, RoundingMode.CEILING);
        }
        return cantidadExacta.setScale(ESCALA_CANTIDAD, RoundingMode.HALF_UP);
    }

    private static void validarNoNegativo(String nombre, int valor) {
        if (valor < 0) {
            throw new IllegalArgumentException("Los " + nombre + " no pueden ser negativos.");
        }
    }

    public record Resultado(
            int paresTrabajados,
            int paresTerminados,
            int paresAprobados,
            int paresRechazados,
            int paresReparables,
            int paresConsiderados,
            BigDecimal cantidadExacta,
            BigDecimal cantidadPagada,
            BigDecimal tarifa,
            String baseCalculo,
            String tipoCantidadPago,
            String reglaFraccion,
            BigDecimal monto,
            int paresPagados,
            int paresNoPagados
    ) {
        public boolean tienePago() {
            return monto.compareTo(BigDecimal.ZERO) > 0;
        }
    }
}
