package com.vyro.app.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FichaTecnicaControllerCostoTest {

    private final FichaTecnicaController controller = new FichaTecnicaController(null, null, null);

    @Test
    @DisplayName("Costo por docena es la fuente principal y calcula el par")
    void docenaCalculaPar() {
        BigDecimal par = controller.resolverCostoPorPar(new BigDecimal("390.00"), null, "mano de obra");
        assertThat(par).isEqualByComparingTo("32.50");
    }

    @Test
    @DisplayName("Rechaza costos negativos")
    void rechazaNegativos() {
        assertThatThrownBy(() -> controller.resolverCostoPorPar(new BigDecimal("-1"), null, "mano de obra"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no puede ser negativo");
        assertThatThrownBy(() -> controller.resolverCostoPorPar(null, new BigDecimal("-0.01"), "otros gastos"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no puede ser negativo");
    }

    @Test
    @DisplayName("Detecta inconsistencia entre docena y par")
    void detectaInconsistencia() {
        assertThatThrownBy(() -> controller.resolverCostoPorPar(new BigDecimal("390.00"), new BigDecimal("10.00"), "mano de obra"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no coincide");
    }

    @Test
    @DisplayName("Docena cero y par positivo es inconsistente")
    void docenaCeroParPositivoEsInconsistente() {
        assertThatThrownBy(() -> controller.resolverCostoPorPar(new BigDecimal("0"), new BigDecimal("5.00"), "otros gastos"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no coincide");
    }

    @Test
    @DisplayName("Ambos vacíos devuelve cero")
    void ambosVaciosDevuelveCero() {
        assertThat(controller.resolverCostoPorPar(null, null, "mano de obra")).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Docena cero y par cero es válido")
    void cerosSonValidos() {
        assertThat(controller.resolverCostoPorPar(new BigDecimal("0"), new BigDecimal("0"), "mano de obra"))
                .isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Solo par (compatibilidad histórica) se acepta")
    void soloParCompatibilidad() {
        assertThat(controller.resolverCostoPorPar(null, new BigDecimal("32.50"), "mano de obra"))
                .isEqualByComparingTo("32.50");
    }
}
