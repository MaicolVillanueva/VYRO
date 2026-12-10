package com.vyro.app.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CalculadoraConsumoTest {

    @Test
    @DisplayName("1. Consumo por par conserva la cantidad original")
    void consumoPorParConservaCantidadOriginal() {
        BigDecimal original = new BigDecimal("2.50000000");

        assertThat(CalculadoraConsumo.porPar(original, CalculadoraConsumo.BASE_PAR))
                .isEqualByComparingTo("2.50000000");
        assertThat(CalculadoraConsumo.porDocena(original, CalculadoraConsumo.BASE_PAR))
                .isEqualByComparingTo("30.00000000");
        assertThat(CalculadoraConsumo.requerido(original, CalculadoraConsumo.BASE_PAR, 12))
                .isEqualByComparingTo("30.00000000");
    }

    @Test
    @DisplayName("2. Consumo por docena se normaliza a par sin perder el dato original")
    void consumoPorDocenaSeNormalizaAPar() {
        BigDecimal original = new BigDecimal("3.00000000");

        assertThat(CalculadoraConsumo.porPar(original, CalculadoraConsumo.BASE_DOCENA))
                .isEqualByComparingTo("0.25000000");
        assertThat(CalculadoraConsumo.porDocena(original, CalculadoraConsumo.BASE_DOCENA))
                .isEqualByComparingTo("3.00000000");
        assertThat(CalculadoraConsumo.requerido(original, CalculadoraConsumo.BASE_DOCENA, 6))
                .isEqualByComparingTo("1.50000000");
    }

    @Test
    @DisplayName("3. El requerimiento no redondea prematuramente el consumo por par")
    void requerimientoEvitaRedondeoPrematuro() {
        BigDecimal original = new BigDecimal("0.33333333");

        BigDecimal porParRedondeado = CalculadoraConsumo.porPar(original, CalculadoraConsumo.BASE_DOCENA);
        BigDecimal requerido = CalculadoraConsumo.requerido(original, CalculadoraConsumo.BASE_DOCENA, 12);

        assertThat(porParRedondeado).isEqualByComparingTo("0.02777778");
        assertThat(requerido).isEqualByComparingTo("0.33333333");
        assertThat(requerido.compareTo(porParRedondeado.multiply(BigDecimal.valueOf(12)))).isNotZero();
    }

    @Test
    @DisplayName("4. La capacidad de pares y docenas se calcula con el stock disponible")
    void capacidadParesYDocenas() {
        BigDecimal stock = new BigDecimal("61");
        BigDecimal original = new BigDecimal("2.5");

        assertThat(CalculadoraConsumo.paresMaximos(stock, original, CalculadoraConsumo.BASE_PAR))
                .isEqualTo(24);
        assertThat(CalculadoraConsumo.docenasCompletas(stock, original, CalculadoraConsumo.BASE_PAR))
                .isEqualTo(2);
        assertThat(CalculadoraConsumo.sobranteTrasDocenas(
                stock, original, CalculadoraConsumo.BASE_PAR, 2))
                .isEqualByComparingTo("1");
    }

    @Test
    @DisplayName("5. Los costos por par y por docena usan la misma cantidad original")
    void costosPorParYDocena() {
        BigDecimal original = new BigDecimal("3");
        BigDecimal costoUnitario = new BigDecimal("10");

        assertThat(CalculadoraConsumo.costoPorPar(original, CalculadoraConsumo.BASE_DOCENA, costoUnitario))
                .isEqualByComparingTo("2.5");
        assertThat(CalculadoraConsumo.costoPorDocena(original, CalculadoraConsumo.BASE_DOCENA, costoUnitario))
                .isEqualByComparingTo("30");
    }
}
