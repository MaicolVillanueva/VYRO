package com.vyro.app.entity;

import com.vyro.app.util.CalculadoraConsumo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class DetalleFichaTecnicaTest {

    @Test
    @DisplayName("11. La ficha conserva cantidad original, base y consumo normalizado")
    void conservaCantidadOriginalBaseYNormalizado() {
        DetalleFichaTecnica detalle = detalle(new BigDecimal("3"), CalculadoraConsumo.BASE_DOCENA);

        assertThat(detalle.getCantidadOriginal()).isEqualByComparingTo("3.00000000");
        assertThat(detalle.getBaseConsumo()).isEqualTo(CalculadoraConsumo.BASE_DOCENA);
        assertThat(detalle.getConsumoPorPar()).isEqualByComparingTo("0.25000000");
        assertThat(detalle.getCantidadPorPar()).isEqualByComparingTo("0.25000000");
        assertThat(detalle.getConsumoPorDocena()).isEqualByComparingTo("3.00000000");
        assertThat(detalle.getConsumoRequerido(6)).isEqualByComparingTo("1.50000000");
    }

    @Test
    @DisplayName("12. Una excepción histórica por talla no modifica el costo/consumo general")
    void consumoTallaNoModificaCostoGeneral() {
        Talla talla = new Talla();
        talla.setNombre("40");
        talla.setOrden(1);
        talla.setEstado(true);
        setId(talla, 1);

        DetalleFichaTecnica detalle = detalle(new BigDecimal("0.25"), CalculadoraConsumo.BASE_PAR);
        ConsumoFichaTalla override = new ConsumoFichaTalla();
        override.setTalla(talla);
        override.setConsumoPorPar(new BigDecimal("0.75"));
        detalle.agregarConsumoTalla(override);

        // Regla de negocio: la talla no altera el costo/consumo promedio.
        assertThat(detalle.getConsumoPorPar(talla)).isEqualByComparingTo("0.25000000");
        assertThat(detalle.getConsumoRequeridoPorTalla(12, talla)).isEqualByComparingTo("3.00000000");
        assertThat(detalle.getConsumoRequeridoPorTalla(12, null)).isEqualByComparingTo("3.00000000");
        assertThat(detalle.getCostoPorPar(talla)).isEqualByComparingTo("2.50000000");
        assertThat(detalle.getCostoPorDocena(talla)).isEqualByComparingTo("30.00000000");
    }

    @Test
    @DisplayName("13. Sin override de talla se usa el consumo general")
    void sinOverrideUsaConsumoGeneral() {
        Talla talla = new Talla();
        talla.setNombre("41");
        talla.setOrden(2);
        talla.setEstado(true);
        setId(talla, 2);

        DetalleFichaTecnica detalle = detalle(new BigDecimal("0.4"), CalculadoraConsumo.BASE_PAR);

        assertThat(detalle.tieneConsumoTalla(talla)).isFalse();
        assertThat(detalle.getConsumoPorPar(talla)).isEqualByComparingTo("0.4");
        assertThat(detalle.getConsumoRequeridoPorTalla(5, talla)).isEqualByComparingTo("2.00000000");
    }

    @Test
    @DisplayName("14. El costo por docena se obtiene desde la cantidad original")
    void costoPorDocenaDesdeCantidadOriginal() {
        DetalleFichaTecnica detalle = detalle(new BigDecimal("2"), CalculadoraConsumo.BASE_PAR);

        assertThat(detalle.getCostoPorPar()).isEqualByComparingTo("20.00000000");
        assertThat(detalle.getCostoPorDocena()).isEqualByComparingTo("240.00000000");
    }

    private DetalleFichaTecnica detalle(BigDecimal cantidad, String base) {
        Material material = new Material();
        material.setCostoPromedio(new BigDecimal("10"));

        DetalleFichaTecnica detalle = new DetalleFichaTecnica();
        detalle.setMaterial(material);
        detalle.setCantidadOriginal(cantidad);
        detalle.setBaseConsumo(base);
        detalle.setConsumoPorPar(CalculadoraConsumo.porPar(cantidad, base));
        return detalle;
    }

    private void setId(Talla talla, Integer id) {
        try {
            var field = Talla.class.getDeclaredField("idTalla");
            field.setAccessible(true);
            field.set(talla, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
