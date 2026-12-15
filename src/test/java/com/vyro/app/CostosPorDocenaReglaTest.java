package com.vyro.app;

import com.vyro.app.entity.DetalleFichaTecnica;
import com.vyro.app.entity.FichaTecnica;
import com.vyro.app.entity.Material;
import com.vyro.app.entity.Modelo;
import com.vyro.app.entity.Talla;
import com.vyro.app.util.CalculadoraConsumo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CostosPorDocenaReglaTest {

    @Test
    @DisplayName("Costo por docena/par es uniforme aunque la distribución por tallas cambie")
    void costoUniformeIndependienteDeDistribucionPorTallas() {
        FichaTecnica ficha = fichaBase();

        int[] distA = {2, 3, 4, 3}; // 12 pares
        int[] distB = {1, 2, 5, 4}; // 12 pares, distinta distribución
        assertThat(total(distA)).isEqualTo(12);
        assertThat(total(distB)).isEqualTo(12);

        // La distribución por talla es operativa; no entra al cálculo de costo.
        assertThat(ficha.getCostoFabricacionEfectivoPorDocena()).isEqualByComparingTo("390.00");
        assertThat(ficha.getCostoFabricacionEfectivoPorPar()).isEqualByComparingTo("32.50");
        assertThat(ficha.getCostoFabricacionEfectivoPorPar())
                .isEqualByComparingTo(ficha.getCostoFabricacionEfectivoPorDocena()
                        .divide(new BigDecimal("12"), 2, java.math.RoundingMode.HALF_UP));
    }

    @Test
    @DisplayName("1, 2 y 10 docenas escalan linealmente con el mismo costo promedio por par")
    void escaladoLinealPorDocenas() {
        FichaTecnica ficha = fichaBase();
        BigDecimal porPar = ficha.getCostoFabricacionEfectivoPorPar();
        BigDecimal porDocena = ficha.getCostoFabricacionEfectivoPorDocena();

        assertThat(porPar.multiply(new BigDecimal("12"))).isEqualByComparingTo(porDocena);
        assertThat(porPar.multiply(new BigDecimal("24"))).isEqualByComparingTo(porDocena.multiply(new BigDecimal("2")));
        assertThat(porPar.multiply(new BigDecimal("120"))).isEqualByComparingTo(porDocena.multiply(new BigDecimal("10")));
        assertThat(porDocena.divide(new BigDecimal("12"), 2, java.math.RoundingMode.HALF_UP)).isEqualByComparingTo(porPar);
        assertThat(porDocena.multiply(new BigDecimal("2")).divide(new BigDecimal("24"), 2, java.math.RoundingMode.HALF_UP)).isEqualByComparingTo(porPar);
        assertThat(porDocena.multiply(new BigDecimal("10")).divide(new BigDecimal("120"), 2, java.math.RoundingMode.HALF_UP)).isEqualByComparingTo(porPar);
    }

    @Test
    @DisplayName("Tallas distintas no cambian costo por par ni por docena")
    void tallasDistintasNoCambianCosto() {
        FichaTecnica ficha = fichaBase();
        Talla t36 = talla("36");
        Talla t39 = talla("39");
        Talla t42 = talla("42");

        assertThat(ficha.getCostoMaterialesPorPar(t36)).isEqualByComparingTo(ficha.getCostoMaterialesPorPar(t39));
        assertThat(ficha.getCostoMaterialesPorPar(t39)).isEqualByComparingTo(ficha.getCostoMaterialesPorPar(t42));
        assertThat(ficha.getCostoFabricacionPorPar()).isEqualByComparingTo("32.50");
        assertThat(ficha.getCostoFabricacionPorDocena()).isEqualByComparingTo("390.00");
    }

    private FichaTecnica fichaBase() {
        Modelo modelo = new Modelo();

        // Material: 2 unidades por par, costo unitario 10 => 20/par => 240/docena
        Material cuero = material("Cuero", "10.00000000");
        DetalleFichaTecnica d1 = detalle(cuero, new BigDecimal("2.00000000"), CalculadoraConsumo.BASE_PAR);

        FichaTecnica ficha = new FichaTecnica();
        ficha.setModelo(modelo);
        ficha.setCostoManoObraPorPar(new BigDecimal("10.00")); // 120 por docena
        ficha.setOtrosGastosPorPar(new BigDecimal("2.50"));    // 30 por docena
        ficha.getDetalles().add(d1);
        // Total: 240 + 120 + 30 = 390/docena; 32.50/par
        return ficha;
    }

    private DetalleFichaTecnica detalle(Material material, BigDecimal cantidad, String base) {
        DetalleFichaTecnica d = new DetalleFichaTecnica();
        d.setMaterial(material);
        d.setCantidadOriginal(cantidad);
        d.setBaseConsumo(base);
        d.setConsumoPorPar(CalculadoraConsumo.porPar(cantidad, base));
        return d;
    }

    private Material material(String nombre, String costo) {
        Material m = new Material();
        m.setNombre(nombre);
        m.setCostoPromedio(new BigDecimal(costo));
        return m;
    }

    private Talla talla(String nombre) {
        Talla t = new Talla();
        t.setNombre(nombre);
        return t;
    }

    private int total(int[] dist) {
        int s = 0;
        for (int v : dist) s += v;
        return s;
    }
}
