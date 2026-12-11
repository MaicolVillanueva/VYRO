package com.vyro.app.util;

import com.vyro.app.entity.ConsumoMaterialLote;
import com.vyro.app.entity.DetalleFichaTecnica;
import com.vyro.app.entity.FichaTecnica;
import com.vyro.app.entity.LoteProduccion;
import com.vyro.app.entity.Material;
import com.vyro.app.entity.Modelo;
import com.vyro.app.entity.ProductoVariante;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CostosYPreciosTest {

    @Test
    @DisplayName("6. El costo promedio ponderado usa stock y costo anterior")
    void costoPromedioPonderado() {
        BigDecimal nuevo = CostoPromedioCalculator.calcular(
                new BigDecimal("100"), new BigDecimal("10"),
                new BigDecimal("100"), new BigDecimal("15"));

        assertThat(nuevo).isEqualByComparingTo("12.50000000");
    }

    @Test
    @DisplayName("7. Calcular un nuevo promedio no altera el costo historico ya guardado")
    void costoHistoricoNoSeAltera() {
        BigDecimal costoHistorico = new BigDecimal("10.00000000");

        CostoPromedioCalculator.calcular(
                new BigDecimal("100"), costoHistorico,
                new BigDecimal("100"), new BigDecimal("15"));

        assertThat(costoHistorico).isEqualByComparingTo("10.00000000");
    }

    @Test
    @DisplayName("8. El precio por docena conserva el total monetario al convertirlo a par")
    void precioDocenaConservaTotal() {
        BigDecimal precioPorPar = PrecioVentaCalculator.precioPorPar(new BigDecimal("120"), CalculadoraConsumo.BASE_DOCENA);

        assertThat(precioPorPar).isEqualByComparingTo("10.00000000");
        assertThat(PrecioVentaCalculator.precioPorDocena(precioPorPar, CalculadoraConsumo.BASE_PAR))
                .isEqualByComparingTo("120.00");
        assertThat(PrecioVentaCalculator.subtotal(precioPorPar, 12))
                .isEqualByComparingTo("120.00");
    }

    @Test
    @DisplayName("9. El subtotal redondea una sola vez al final de la linea")
    void subtotalRedondeaAlFinal() {
        BigDecimal precioPorPar = new BigDecimal("10.004");

        assertThat(PrecioVentaCalculator.subtotal(precioPorPar, 12))
                .isEqualByComparingTo("120.05");
    }

    @Test
    @DisplayName("10. La ficha separa materiales, mano de obra, otros gastos, margen y utilidad")
    void fichaSeparaComponentesDeCosto() {
        Material material = new Material();
        material.setCostoPromedio(new BigDecimal("20"));

        DetalleFichaTecnica detalle = new DetalleFichaTecnica();
        detalle.setMaterial(material);
        detalle.setCantidadOriginal(BigDecimal.ONE);
        detalle.setBaseConsumo(CalculadoraConsumo.BASE_PAR);
        detalle.setConsumoPorPar(CalculadoraConsumo.porPar(BigDecimal.ONE, CalculadoraConsumo.BASE_PAR));

        FichaTecnica ficha = new FichaTecnica();
        ficha.setCostoManoObraPorPar(new BigDecimal("10"));
        ficha.setOtrosGastosPorPar(new BigDecimal("5"));
        ficha.getDetalles().add(detalle);

        Modelo modelo = new Modelo();
        modelo.setPrecioBase(new BigDecimal("100"));
        modelo.setPrecioDocena(new BigDecimal("1200"));
        ficha.setModelo(modelo);

        assertThat(ficha.getCostoMaterialesPorPar()).isEqualByComparingTo("20.00000000");
        assertThat(ficha.getCostoFabricacionPorPar()).isEqualByComparingTo("35.00000000");
        assertThat(ficha.getMargenBrutoPorPar()).isEqualByComparingTo("80.00");
        assertThat(ficha.getUtilidadNetaPorPar()).isEqualByComparingTo("65.00");
        assertThat(ficha.getPrecioVentaPorDocena()).isEqualByComparingTo("1200");
        assertThat(ficha.getCostoMaterialesPorDocena()).isEqualByComparingTo("240");
    }

    @Test
    @DisplayName("12. El precio por docena por linea conserva el total en cantidades parciales")
    void precioDocenaPorLineaConservaTotalEnCantidadesParciales() {
        BigDecimal precioPorPar = PrecioVentaCalculator.precioPorPar(
                new BigDecimal("100"), CalculadoraConsumo.BASE_DOCENA);

        assertThat(precioPorPar).isEqualByComparingTo("8.33333333");
        assertThat(PrecioVentaCalculator.subtotal(precioPorPar, 6))
                .isEqualByComparingTo("50.00");
        assertThat(PrecioVentaCalculator.subtotal(precioPorPar, 13))
                .isEqualByComparingTo("108.33");
    }

    @Test
    @DisplayName("11. La variante hereda el precio por docena configurado en el modelo")
    void varianteHeredaPrecioDocenaDelModelo() {
        Modelo modelo = new Modelo();
        modelo.setPrecioBase(new BigDecimal("10"));
        modelo.setPrecioDocena(new BigDecimal("100"));

        ProductoVariante heredada = new ProductoVariante();
        heredada.setModelo(modelo);

        assertThat(heredada.getPrecioEfectivoPorDocena()).isEqualByComparingTo("100.00");

        ProductoVariante conPrecioPropio = new ProductoVariante();
        conPrecioPropio.setModelo(modelo);
        conPrecioPropio.setPrecioVenta(new BigDecimal("12.5"));

        assertThat(conPrecioPropio.getPrecioEfectivoPorDocena()).isEqualByComparingTo("150.00");
    }

    @Test
    @DisplayName("13. Una docena de S/ 85 repartida en 3 lineas de 4 pares suma exactamente S/ 85.00")
    void distribucionCentimosDocena() {
        List<PrecioVentaCalculator.LineaPrecio> lineas = List.of(
                new PrecioVentaCalculator.LineaPrecio("MOD-1", 4, new BigDecimal("85"), "DOCENA"),
                new PrecioVentaCalculator.LineaPrecio("MOD-1", 4, new BigDecimal("85"), "DOCENA"),
                new PrecioVentaCalculator.LineaPrecio("MOD-1", 4, new BigDecimal("85"), "DOCENA"));

        List<BigDecimal> subtotales = PrecioVentaCalculator.distribuirSubtotales(lineas);

        assertThat(subtotales.get(0)).isEqualByComparingTo("28.34");
        assertThat(subtotales.get(1)).isEqualByComparingTo("28.33");
        assertThat(subtotales.get(2)).isEqualByComparingTo("28.33");
        assertThat(subtotales.stream().reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("85.00");
    }

    @Test
    @DisplayName("14. La distribucion de centimos agrupa por referencia, base y precio")
    void distribucionCentimosAgrupaPorReferenciaBaseYPrecio() {
        List<PrecioVentaCalculator.LineaPrecio> lineas = List.of(
                new PrecioVentaCalculator.LineaPrecio("MOD-1", 1, new BigDecimal("85"), "DOCENA"),
                new PrecioVentaCalculator.LineaPrecio("MOD-2", 1, new BigDecimal("85"), "DOCENA"),
                new PrecioVentaCalculator.LineaPrecio("MOD-1", 1, new BigDecimal("85"), "PAR"));

        List<BigDecimal> subtotales = PrecioVentaCalculator.distribuirSubtotales(lineas);

        assertThat(subtotales.get(0)).isEqualByComparingTo("7.08");
        assertThat(subtotales.get(1)).isEqualByComparingTo("7.08");
        assertThat(subtotales.get(2)).isEqualByComparingTo("85.00");
        assertThat(subtotales.stream().reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("99.16");
    }

    @Test
    @DisplayName("15. Los consumos migrados se diferencian de los confirmados manualmente")
    void consumosMigradosSeDiferencianDeLosConfirmados() {
        LoteProduccion lote = new LoteProduccion();

        ConsumoMaterialLote migrado = new ConsumoMaterialLote();
        migrado.setEstado("CONFIRMADO");
        migrado.setOrigenDatos("MIGRADO");
        migrado.setConfirmadoManual(false);

        ConsumoMaterialLote manual = new ConsumoMaterialLote();
        manual.setEstado("CONFIRMADO");
        manual.setOrigenDatos("REGISTRADO");
        manual.setConfirmadoManual(true);

        ConsumoMaterialLote pendiente = new ConsumoMaterialLote();
        pendiente.setEstado("PLANIFICADO");
        pendiente.setOrigenDatos("REGISTRADO");

        lote.getConsumos().add(migrado);
        lote.getConsumos().add(manual);
        lote.getConsumos().add(pendiente);

        assertThat(lote.getConsumosMigrados()).isEqualTo(1);
        assertThat(lote.getConsumosPendientes()).isEqualTo(1);
        assertThat(lote.isConsumoConfirmado()).isFalse();
    }
}
