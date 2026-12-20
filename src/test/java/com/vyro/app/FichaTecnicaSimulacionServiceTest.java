package com.vyro.app;

import com.vyro.app.entity.InventarioMaterial;
import com.vyro.app.entity.Material;
import com.vyro.app.entity.Modelo;
import com.vyro.app.entity.UnidadMedida;
import com.vyro.app.service.FichaTecnicaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FichaTecnicaSimulacionServiceTest extends IntegracionBaseTest {

    @Test
    @DisplayName("Simulacion con stock suficiente: costos de lote, maximos y sin modificar stock")
    void stockSuficienteCalculaLoteYNoModificaStock() {
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material cuero = crearMaterial(und, "MAT-SUF-1", "10.00000000"); // 2 por par => 20/par
        Material suela = crearMaterial(und, "MAT-SUF-2", "5.00000000");  // 1 por par => 5/par
        InventarioMaterial invCuero = crearInventarioMaterial(cuero, "500");
        InventarioMaterial invSuela = crearInventarioMaterial(suela, "500");

        Modelo modelo = crearModelo("SIM-SUF");
        fichaService.guardarNuevaVersion(
                modelo.getIdModelo(), "Ficha simulacion",
                new BigDecimal("10.00"), new BigDecimal("2.50"),
                List.of(cuero.getIdMaterial(), suela.getIdMaterial()),
                List.of(new BigDecimal("2.00000000"), new BigDecimal("1.00000000")),
                List.of("PAR", "PAR"));

        long movimientosAntes = movimientoMaterialRepo.count();
        BigDecimal stockCueroAntes = inventarioMaterialRepo.findById(invCuero.getIdInventarioMaterial())
                .orElseThrow().getStockActual();
        BigDecimal stockSuelaAntes = inventarioMaterialRepo.findById(invSuela.getIdInventarioMaterial())
                .orElseThrow().getStockActual();

        FichaTecnicaService.ResultadoSimulacion r = fichaService.simularProduccion(modelo.getIdModelo(), 12);

        assertThat(r.isCompleto()).isTrue();
        assertThat(r.paresObjetivo()).isEqualTo(12);
        assertThat(r.paresPendientes()).isEqualTo(0);
        assertThat(r.maxParesPosibles()).isEqualTo(250); // limitante: cuero 500/2
        assertThat(r.maxDocenasCompletas()).isEqualTo(20); // limitante: cuero 500/24
        assertThat(r.getMaterialLimitante()).isEqualTo("Material MAT-SUF-1");

        // Costos lote (12 pares = 1 docena): materiales 25/par*12=300, MO 10*12=120, otros 2.5*12=30, total 450
        assertThat(r.costoMaterialesEstimado()).isEqualByComparingTo("300.00");
        assertThat(r.costoManoObraEstimado()).isEqualByComparingTo("120.00");
        assertThat(r.otrosGastosEstimados()).isEqualByComparingTo("30.00");
        assertThat(r.costoTotalEstimado()).isEqualByComparingTo("450.00");

        // La simulacion no modifica existencias ni genera movimientos.
        InventarioMaterial cueroDespues = inventarioMaterialRepo.findById(invCuero.getIdInventarioMaterial()).orElseThrow();
        InventarioMaterial suelaDespues = inventarioMaterialRepo.findById(invSuela.getIdInventarioMaterial()).orElseThrow();
        assertThat(cueroDespues.getStockActual()).isEqualByComparingTo(stockCueroAntes);
        assertThat(suelaDespues.getStockActual()).isEqualByComparingTo(stockSuelaAntes);
        assertThat(movimientoMaterialRepo.count()).isEqualTo(movimientosAntes);
        boolean hayMovimientosDeMaterialesSimulados = movimientoMaterialRepo.findAll().stream()
                .anyMatch(m -> {
                    Integer idMat = m.getMaterial() != null ? m.getMaterial().getIdMaterial() : null;
                    return cuero.getIdMaterial().equals(idMat) || suela.getIdMaterial().equals(idMat);
                });
        assertThat(hayMovimientosDeMaterialesSimulados).isFalse();
    }

    @Test
    @DisplayName("Simulacion con stock parcial identifica faltantes, pendientes y material limitante")
    void stockParcialCalculaFaltantes() {
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material cuero = crearMaterial(und, "MAT-PAR-1", "10.00000000"); // 2 por par, stock 10 => 5 pares
        Material suela = crearMaterial(und, "MAT-PAR-2", "5.00000000");  // 1 por par, stock 100
        crearInventarioMaterial(cuero, "10");
        crearInventarioMaterial(suela, "100");

        Modelo modelo = crearModelo("SIM-PARCIAL");
        fichaService.guardarNuevaVersion(
                modelo.getIdModelo(), "Ficha parcial",
                new BigDecimal("10.00"), new BigDecimal("0.00"),
                List.of(cuero.getIdMaterial(), suela.getIdMaterial()),
                List.of(new BigDecimal("2.00000000"), new BigDecimal("1.00000000")),
                List.of("PAR", "PAR"));

        FichaTecnicaService.ResultadoSimulacion r = fichaService.simularProduccion(modelo.getIdModelo(), 12);

        assertThat(r.isCompleto()).isFalse();
        assertThat(r.paresObjetivo()).isEqualTo(12);
        assertThat(r.maxParesPosibles()).isEqualTo(5);
        assertThat(r.maxDocenasCompletas()).isEqualTo(0);
        assertThat(r.paresPendientes()).isEqualTo(7);
        assertThat(r.getMaterialLimitante()).isEqualTo("Material MAT-PAR-1");

        FichaTecnicaService.LineaSimulacion lineaCuero = r.lineas().stream()
                .filter(l -> l.material().getCodigo().equals("MAT-PAR-1")).findFirst().orElseThrow();
        assertThat(lineaCuero.requerido()).isEqualByComparingTo("24");
        assertThat(lineaCuero.disponible()).isEqualByComparingTo("10");
        assertThat(lineaCuero.faltante()).isEqualByComparingTo("14");
        assertThat(lineaCuero.isSuficiente()).isFalse();
    }

    @Test
    @DisplayName("Simulacion con inventario existente en cero: fabricable 0 y faltante total")
    void stockCeroConInventario() {
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material cuero = crearMaterial(und, "MAT-CERO-1", "10.00000000");
        crearInventarioMaterial(cuero, "0");

        Modelo modelo = crearModelo("SIM-CERO");
        fichaService.guardarNuevaVersion(
                modelo.getIdModelo(), "Ficha stock cero",
                new BigDecimal("0.00"), new BigDecimal("0.00"),
                List.of(cuero.getIdMaterial()),
                List.of(new BigDecimal("1.00000000")),
                List.of("PAR"));

        FichaTecnicaService.ResultadoSimulacion r = fichaService.simularProduccion(modelo.getIdModelo(), 6);

        assertThat(r.isCompleto()).isFalse();
        assertThat(r.maxParesPosibles()).isEqualTo(0);
        assertThat(r.maxDocenasCompletas()).isEqualTo(0);
        assertThat(r.paresPendientes()).isEqualTo(6);
        assertThat(r.lineas().get(0).faltante()).isEqualByComparingTo("6");
    }

    @Test
    @DisplayName("Simulacion sin registro de inventario: trata stock como cero y no modifica BD")
    void sinRegistroInventario() {
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material cuero = crearMaterial(und, "MAT-NOINV-1", "10.00000000");
        // Sin crear InventarioMaterial: el servicio debe tratar disponible como cero.

        Modelo modelo = crearModelo("SIM-NOINV");
        fichaService.guardarNuevaVersion(
                modelo.getIdModelo(), "Ficha sin inventario",
                new BigDecimal("0.00"), new BigDecimal("0.00"),
                List.of(cuero.getIdMaterial()),
                List.of(new BigDecimal("2.00000000")),
                List.of("PAR"));

        long movimientosAntes = movimientoMaterialRepo.count();
        FichaTecnicaService.ResultadoSimulacion r = fichaService.simularProduccion(modelo.getIdModelo(), 3);

        assertThat(r.isCompleto()).isFalse();
        assertThat(r.maxParesPosibles()).isEqualTo(0);
        assertThat(r.paresPendientes()).isEqualTo(3);
        assertThat(r.lineas().get(0).disponible()).isEqualByComparingTo("0");
        assertThat(r.lineas().get(0).faltante()).isEqualByComparingTo("6");
        assertThat(inventarioMaterialRepo.findByMaterialIdMaterial(cuero.getIdMaterial())).isEmpty();
        assertThat(movimientoMaterialRepo.count()).isEqualTo(movimientosAntes);
    }

    @Test
    @DisplayName("Simulacion por docena (0.5 y 2 docenas) respeta conversion y costos del lote")
    void simulaPorDocenas() {
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material cuero = crearMaterial(und, "MAT-DOC-1", "10.00000000");
        crearInventarioMaterial(cuero, "1000");

        Modelo modelo = crearModelo("SIM-DOC");
        // 2 unidades por par => 24/docena; costo material 20/par=240/docena; MO 120/docena=10/par; otros 30/docena=2.5/par
        fichaService.guardarNuevaVersion(
                modelo.getIdModelo(), "Ficha docena",
                new BigDecimal("10.00"), new BigDecimal("2.50"),
                List.of(cuero.getIdMaterial()),
                List.of(new BigDecimal("2.00000000")),
                List.of("PAR"));

        FichaTecnicaService.ResultadoSimulacion media = fichaService.simularProduccion(
                modelo.getIdModelo(), new BigDecimal("0.5"), "DOCENA");
        assertThat(media.paresObjetivo()).isEqualTo(6);
        assertThat(media.costoMaterialesEstimado()).isEqualByComparingTo("120.00");
        assertThat(media.costoManoObraEstimado()).isEqualByComparingTo("60.00");
        assertThat(media.otrosGastosEstimados()).isEqualByComparingTo("15.00");
        assertThat(media.costoTotalEstimado()).isEqualByComparingTo("195.00");

        FichaTecnicaService.ResultadoSimulacion dos = fichaService.simularProduccion(
                modelo.getIdModelo(), new BigDecimal("2"), "DOCENA");
        assertThat(dos.paresObjetivo()).isEqualTo(24);
        assertThat(dos.costoMaterialesEstimado()).isEqualByComparingTo("480.00");
        assertThat(dos.costoManoObraEstimado()).isEqualByComparingTo("240.00");
        assertThat(dos.otrosGastosEstimados()).isEqualByComparingTo("60.00");
        assertThat(dos.costoTotalEstimado()).isEqualByComparingTo("780.00");
    }

    @Test
    @DisplayName("Modelo sin receta activa se rechaza con mensaje claro")
    void rechazaSinRecetaActiva() {
        Modelo modelo = crearModelo("SIM-SIN");
        assertThatThrownBy(() -> fichaService.simularProduccion(modelo.getIdModelo(), 12))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no tiene una ficha t");
    }
}
