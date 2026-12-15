package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.service.PagoTrabajadorService;
import com.vyro.app.util.CalculoPagoTrabajo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mejora 9: tarifas por modelo, reglas de fracción, avances acumulados,
 * liquidaciones, pagos y costo real de mano de obra.
 */
class Mejora9PagoTrabajoTest extends IntegracionBaseTest {

    @Test
    @DisplayName("9.1 La tarifa específica del modelo tiene prioridad sobre la general")
    void priorizaTarifaEspecificaDelModelo() {
        Area area = crearArea("Producción");
        Trabajador trabajador = crearTrabajador(area, "T-001");
        Modelo modelo = crearModelo("PRIORIDAD");
        ModalidadPago porDocena = crearModalidad("POR_DOCENA");
        ModalidadPago porPar = crearModalidad("POR_PAR");

        crearTarifa(trabajador, null, porDocena, null,
                "120", baseDocena(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(10));
        TarifaTrabajador especifica = crearTarifa(trabajador, modelo, porPar, null,
                "20", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(5));

        TarifaTrabajador aplicable = pagoService.buscarTarifaAplicable(
                trabajador.getIdTrabajador(), modelo.getIdModelo(), null, LocalDate.now());
        assertThat(aplicable.getIdTarifa()).isEqualTo(especifica.getIdTarifa());

        RegistroTrabajo registro = pagoService.registrarTrabajoPorModelo(
                trabajador.getIdTrabajador(), modelo.getIdModelo(), null,
                12, 12, 12, 0, 0, LocalDate.now(), null);
        assertThat(registro.getMontoGenerado()).isEqualByComparingTo("240.00");
        assertThat(registro.getTarifaMonto()).isEqualByComparingTo("20");
    }

    @Test
    @DisplayName("9.2 La fracción de docena se calcula exacta y solo se redondea al importe final")
    void calculaFraccionDeDocenaSinRedondeoPrevio() {
        CalculoPagoTrabajo.Resultado resultado = CalculoPagoTrabajo.calcular(
                10, 10, 10, 0, 0,
                new BigDecimal("120"), baseDocena(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA);

        assertThat(resultado.cantidadExacta()).isEqualByComparingTo("0.83333333");
        assertThat(resultado.cantidadPagada()).isEqualByComparingTo("0.83333333");
        assertThat(resultado.monto()).isEqualByComparingTo("100.00");
        assertThat(resultado.paresPagados()).isEqualTo(10);
        assertThat(resultado.paresNoPagados()).isZero();
    }

    @Test
    @DisplayName("9.3 Solo docena completa no paga fracciones y acumula docenas cerradas")
    void soloDocenaCompletaNoPagaFracciones() {
        CalculoPagoTrabajo.Resultado diez = CalculoPagoTrabajo.calcular(
                10, 10, 10, 0, 0, new BigDecimal("120"), baseDocena(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_SOLO_DOCENA_COMPLETA);
        assertThat(diez.monto()).isEqualByComparingTo("0.00");
        assertThat(diez.paresPagados()).isZero();
        assertThat(diez.paresNoPagados()).isEqualTo(10);

        CalculoPagoTrabajo.Resultado veintitres = CalculoPagoTrabajo.calcular(
                23, 23, 23, 0, 0, new BigDecimal("120"), baseDocena(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_SOLO_DOCENA_COMPLETA);
        assertThat(veintitres.monto()).isEqualByComparingTo("120.00");
        assertThat(veintitres.paresPagados()).isEqualTo(12);
        assertThat(veintitres.paresNoPagados()).isEqualTo(11);
    }

    @Test
    @DisplayName("9.4 En base docena, solo par completo paga los pares completos aunque no cierren docena")
    void soloParCompletoPagaParesCompletosEnBaseDocena() {
        CalculoPagoTrabajo.Resultado diez = CalculoPagoTrabajo.calcular(
                10, 10, 10, 0, 0, new BigDecimal("120"), baseDocena(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_SOLO_PAR_COMPLETO);
        assertThat(diez.cantidadPagada()).isEqualByComparingTo("0.83333333");
        assertThat(diez.monto()).isEqualByComparingTo("100.00");
        assertThat(diez.paresPagados()).isEqualTo(10);

        CalculoPagoTrabajo.Resultado once = CalculoPagoTrabajo.calcular(
                11, 11, 11, 0, 0, new BigDecimal("120"), baseDocena(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_SOLO_PAR_COMPLETO);
        assertThat(once.monto()).isEqualByComparingTo("110.00");
    }

    @Test
    @DisplayName("9.5 Redondear hacia arriba paga la docena siguiente solo cuando hay fracción")
    void redondearArribaPagaDocenaSiguiente() {
        CalculoPagoTrabajo.Resultado unPar = CalculoPagoTrabajo.calcular(
                1, 1, 1, 0, 0, new BigDecimal("120"), baseDocena(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_REDONDEAR_ARRIBA);
        assertThat(unPar.monto()).isEqualByComparingTo("120.00");
        assertThat(unPar.cantidadPagada()).isEqualByComparingTo("1");

        CalculoPagoTrabajo.Resultado doce = CalculoPagoTrabajo.calcular(
                12, 12, 12, 0, 0, new BigDecimal("120"), baseDocena(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_REDONDEAR_ARRIBA);
        assertThat(doce.monto()).isEqualByComparingTo("120.00");

        CalculoPagoTrabajo.Resultado trece = CalculoPagoTrabajo.calcular(
                13, 13, 13, 0, 0, new BigDecimal("120"), baseDocena(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_REDONDEAR_ARRIBA);
        assertThat(trece.monto()).isEqualByComparingTo("240.00");
    }

    @Test
    @DisplayName("9.6 El registro conserva la tarifa histórica aunque la tarifa se edite después")
    void conservaSnapshotDeTarifa() {
        Area area = crearArea("Producción");
        Trabajador trabajador = crearTrabajador(area, "T-002");
        Modelo modelo = crearModelo("SNAPSHOT");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        TarifaTrabajador tarifa = crearTarifa(trabajador, modelo, modalidad, null,
                "10", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(1));

        RegistroTrabajo registro = pagoService.registrarTrabajoPorModelo(
                trabajador.getIdTrabajador(), modelo.getIdModelo(), null,
                12, 12, 12, 0, 0, LocalDate.now(), null);
        assertThat(registro.getMontoGenerado()).isEqualByComparingTo("120.00");

        tarifa.setMonto(new BigDecimal("15"));
        tarifaRepo.saveAndFlush(tarifa);

        RegistroTrabajo recargado = registroRepo.findById(registro.getIdRegistroTrabajo()).orElseThrow();
        assertThat(recargado.getTarifaMonto()).isEqualByComparingTo("10");
        assertThat(recargado.getMontoGenerado()).isEqualByComparingTo("120.00");
        assertThat(pagoService.totalSinLiquidar(trabajador.getIdTrabajador()))
                .isEqualByComparingTo("120.00");
    }

    @Test
    @DisplayName("9.7 El avance acumulado solo agrega el delta y no paga dos veces")
    void avanceAcumuladoNoDuplicaPago() {
        Area area = crearArea("Producción");
        Usuario usuario = crearUsuario();
        Trabajador trabajador = crearTrabajador(area, "T-003");
        Modelo modelo = crearModelo("AVANCE");
        Talla talla = crearTalla("40", 1);
        Color color = crearColor("Negro");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-AVANCE");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-AVANCE", "5");
        FichaTecnica ficha = crearFicha(modelo, material, "0.5", "0", "0");
        OrdenProduccion orden = crearOrden(usuario, null, modelo, variante, ficha, 12);
        LoteProduccion lote = crearLote(primerDetalle(orden), 12, "EN_PRODUCCION");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        TarifaTrabajador tarifa = crearTarifa(trabajador, modelo, modalidad, null,
                "10", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(1));

        PagoTrabajadorService.ResultadoAvance primera = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa.getIdTarifa(), lote.getIdLote(), modelo.getIdModelo(),
                null, 5, 5, 5, 0, 0, LocalDate.now(), "Primer avance");
        assertThat(primera.montoDelta()).isEqualByComparingTo("50.00");

        PagoTrabajadorService.ResultadoAvance segunda = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa.getIdTarifa(), lote.getIdLote(), modelo.getIdModelo(),
                null, 10, 10, 10, 0, 0, LocalDate.now(), "Segundo avance");
        assertThat(segunda.montoDelta()).isEqualByComparingTo("50.00");
        assertThat(segunda.montoTotal()).isEqualByComparingTo("100.00");
        assertThat(segunda.registro().getAvances()).hasSize(2);

        PagoTrabajadorService.ResultadoAvance repetida = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa.getIdTarifa(), lote.getIdLote(), modelo.getIdModelo(),
                null, 10, 10, 10, 0, 0, LocalDate.now(), "Sin cambios");
        assertThat(repetida.montoDelta()).isEqualByComparingTo("0.00");
        assertThat(repetida.montoTotal()).isEqualByComparingTo("100.00");

        assertThatThrownBy(() -> pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa.getIdTarifa(), lote.getIdLote(), modelo.getIdModelo(),
                null, 4, 4, 4, 0, 0, LocalDate.now(), "Reducción"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no pueden disminuir");
    }

    @Test
    @DisplayName("9.8 La calidad paga según la cantidad configurada y no duplica aprobados")
    void calidadEvitaPagoDuplicado() {
        Area area = crearArea("Calidad");
        Usuario usuario = crearUsuario();
        Trabajador trabajador = crearTrabajador(area, "T-004");
        Modelo modelo = crearModelo("CALIDAD-PAGO");
        Talla talla = crearTalla("41", 2);
        Color color = crearColor("Azul");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-CALIDAD-PAGO");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-CALIDAD", "5");
        FichaTecnica ficha = crearFicha(modelo, material, "0.5", "0", "0");
        OrdenProduccion orden = crearOrden(usuario, null, modelo, variante, ficha, 12);
        LoteProduccion lote = crearLote(primerDetalle(orden), 12, "CONTROL_CALIDAD");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        TarifaTrabajador tarifa = crearTarifa(trabajador, modelo, modalidad, null,
                "5", basePar(), CalculoPagoTrabajo.TIPO_APROBADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(1));

        PagoTrabajadorService.ResultadoAvance primera = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa.getIdTarifa(), lote.getIdLote(), modelo.getIdModelo(),
                null, 12, 12, 8, 2, 2, LocalDate.now(), "Calidad inicial");
        assertThat(primera.montoTotal()).isEqualByComparingTo("40.00");

        PagoTrabajadorService.ResultadoAvance mismaCalidad = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa.getIdTarifa(), lote.getIdLote(), modelo.getIdModelo(),
                null, 12, 12, 8, 2, 2, LocalDate.now(), "Sin cambios");
        assertThat(mismaCalidad.montoDelta()).isEqualByComparingTo("0.00");

        PagoTrabajadorService.ResultadoAvance masAprobados = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa.getIdTarifa(), lote.getIdLote(), modelo.getIdModelo(),
                null, 12, 12, 10, 1, 1, LocalDate.now(), "Reparados aprobados");
        assertThat(masAprobados.montoTotal()).isEqualByComparingTo("50.00");
        assertThat(masAprobados.montoDelta()).isEqualByComparingTo("10.00");
        assertThat(masAprobados.registro().getMontoGenerado()).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("9.9 La liquidación aplica adelantos y descuentos; los pagos parciales dejan saldo")
    void liquidacionConPagosParcialesYSaldo() {
        Area area = crearArea("Producción");
        Usuario usuario = crearUsuario();
        Trabajador trabajador = crearTrabajador(area, "T-005");
        Modelo modelo = crearModelo("LIQUIDACION");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        crearTarifa(trabajador, modelo, modalidad, null,
                "10", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(10));

        pagoService.registrarTrabajoPorModelo(trabajador.getIdTrabajador(), modelo.getIdModelo(), null,
                12, 12, 12, 0, 0, LocalDate.now(), null);
        pagoService.registrarMovimiento(trabajador.getIdTrabajador(), "ADELANTO",
                new BigDecimal("20"), "Adelanto de prueba", usuario.getNombreUsuario());
        pagoService.registrarMovimiento(trabajador.getIdTrabajador(), "DESCUENTO",
                new BigDecimal("10"), "Descuento de prueba", usuario.getNombreUsuario());

        pagoService.generarLiquidacion(trabajador.getIdTrabajador(),
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), "SEMANAL");

        LiquidacionTrabajador liquidacion = pagoService
                .listarLiquidaciones(trabajador.getIdTrabajador()).get(0);
        assertThat(liquidacion.getMontoBruto()).isEqualByComparingTo("120.00");
        assertThat(liquidacion.getMontoAdelantos()).isEqualByComparingTo("20.00");
        assertThat(liquidacion.getMontoDescuentos()).isEqualByComparingTo("10.00");
        assertThat(liquidacion.getMontoNeto()).isEqualByComparingTo("90.00");
        assertThat(liquidacion.getFrecuencia()).isEqualTo("SEMANAL");
        assertThat(liquidacion.getEstado()).isEqualTo("PENDIENTE");

        pagoService.registrarPago(liquidacion.getIdLiquidacion(), new BigDecimal("40.00"),
                "EFECTIVO", null, null, usuario.getNombreUsuario());
        LiquidacionTrabajador parcial = liquidacionRepo.findById(liquidacion.getIdLiquidacion()).orElseThrow();
        assertThat(parcial.getTotalPagado()).isEqualByComparingTo("40.00");
        assertThat(parcial.getSaldoPendiente()).isEqualByComparingTo("50.00");
        assertThat(parcial.getEstado()).isEqualTo("PARCIAL");

        assertThatThrownBy(() -> pagoService.registrarPago(
                liquidacion.getIdLiquidacion(), new BigDecimal("60.00"),
                "EFECTIVO", null, null, usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("supera el saldo");

        pagoService.registrarPago(liquidacion.getIdLiquidacion(), new BigDecimal("50.00"),
                "TRANSFERENCIA", "OP-123", null, usuario.getNombreUsuario());
        LiquidacionTrabajador pagada = liquidacionRepo.findById(liquidacion.getIdLiquidacion()).orElseThrow();
        assertThat(pagada.getTotalPagado()).isEqualByComparingTo("90.00");
        assertThat(pagada.getSaldoPendiente()).isEqualByComparingTo("0.00");
        assertThat(pagada.getEstado()).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName("9.10 La frecuencia de liquidación no altera el importe calculado")
    void frecuenciaNoAlteraCalculo() {
        Area area = crearArea("Producción");
        Trabajador semanal = crearTrabajador(area, "T-006");
        Trabajador mensual = crearTrabajador(area, "T-007");
        Modelo modelo = crearModelo("FRECUENCIA");
        ModalidadPago modalidad = crearModalidad("POR_PAR");

        crearTarifa(semanal, modelo, modalidad, null, "10", basePar(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_FRACCION_EXACTA,
                "SEMANAL", LocalDate.now().minusDays(10));
        crearTarifa(mensual, modelo, modalidad, null, "10", basePar(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_FRACCION_EXACTA,
                "MENSUAL", LocalDate.now().minusDays(10));

        RegistroTrabajo registroSemanal = pagoService.registrarTrabajoPorModelo(
                semanal.getIdTrabajador(), modelo.getIdModelo(), null,
                12, 12, 12, 0, 0, LocalDate.now(), null);
        RegistroTrabajo registroMensual = pagoService.registrarTrabajoPorModelo(
                mensual.getIdTrabajador(), modelo.getIdModelo(), null,
                12, 12, 12, 0, 0, LocalDate.now(), null);

        pagoService.generarLiquidacion(semanal.getIdTrabajador(),
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), "SEMANAL");
        pagoService.generarLiquidacion(mensual.getIdTrabajador(),
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(1), "MENSUAL");

        LiquidacionTrabajador liqSemanal = pagoService.listarLiquidaciones(semanal.getIdTrabajador()).get(0);
        LiquidacionTrabajador liqMensual = pagoService.listarLiquidaciones(mensual.getIdTrabajador()).get(0);

        assertThat(registroSemanal.getMontoGenerado()).isEqualByComparingTo("120.00");
        assertThat(registroMensual.getMontoGenerado()).isEqualByComparingTo("120.00");
        assertThat(liqSemanal.getMontoNeto()).isEqualByComparingTo(liqMensual.getMontoNeto());
        assertThat(liqSemanal.getMontoNeto()).isEqualByComparingTo("120.00");
        assertThat(liqSemanal.getFrecuencia()).isEqualTo("SEMANAL");
        assertThat(liqMensual.getFrecuencia()).isEqualTo("MENSUAL");
    }

    @Test
    @DisplayName("9.11 El costo real por modelo integra etapas y usa la ficha como respaldo sin datos")
    void costoManoObraRealSeIntegraYUsaSnapshotSinDatos() {
        Area area = crearArea("Producción");
        Trabajador trabajador = crearTrabajador(area, "T-008");
        Modelo modelo = crearModelo("COSTO-REAL");
        Modelo sinDatos = crearModelo("COSTO-FICHA");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-COSTO", "10");

        FichaTecnica ficha = crearFicha(modelo, material, "0.5", "5", "1");
        FichaTecnica fichaRespaldo = crearFicha(sinDatos, material, "0.5", "7", "1");
        List<EtapaProduccion> etapas = crearEtapasEstandar();
        crearTarifa(trabajador, modelo, modalidad, etapas.get(0), "6", basePar(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_FRACCION_EXACTA,
                "SEMANAL", LocalDate.now().minusDays(10));
        crearTarifa(trabajador, modelo, modalidad, etapas.get(1), "4", basePar(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_FRACCION_EXACTA,
                "SEMANAL", LocalDate.now().minusDays(10));

        pagoService.registrarTrabajoPorModelo(trabajador.getIdTrabajador(), modelo.getIdModelo(),
                etapas.get(0).getIdEtapa(), 12, 12, 12, 0, 0, LocalDate.now(), null);
        pagoService.registrarTrabajoPorModelo(trabajador.getIdTrabajador(), modelo.getIdModelo(),
                etapas.get(1).getIdEtapa(), 12, 12, 12, 0, 0, LocalDate.now(), null);

        PagoTrabajadorService.CostoManoObraModelo real =
                pagoService.calcularCostoManoObraModelo(modelo.getIdModelo());
        assertThat(real.real()).isTrue();
        assertThat(real.costoPorPar()).isEqualByComparingTo("10");
        assertThat(real.registrosUsados()).isEqualTo(2);

        FichaTecnica conCostoReal = fichaService.buscarActivaPorModelo(modelo.getIdModelo()).orElseThrow();
        assertThat(conCostoReal.getCostoManoObraEfectivoPorPar()).isEqualByComparingTo("10");
        assertThat(conCostoReal.getCostoFabricacionEfectivoPorPar()).isEqualByComparingTo("16");

        FichaTecnica respaldo = fichaService.buscarActivaPorModelo(sinDatos.getIdModelo()).orElseThrow();
        assertThat(respaldo.getCostoManoObraEfectivoPorPar()).isEqualByComparingTo("7");
        assertThat(fichaRespaldo.getCostoManoObraPorPar()).isEqualByComparingTo("7");
        assertThat(ficha.getCostoManoObraPorPar()).isEqualByComparingTo("5");
    }

    @Test
    @DisplayName("9.12 El registro manual rechaza cantidades que no representan pares completos")
    void registroManualNoRedondeaCantidades() {
        Area area = crearArea("Producción");
        Trabajador trabajador = crearTrabajador(area, "T-009");
        Modelo modelo = crearModelo("MANUAL");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        TarifaTrabajador tarifa = crearTarifa(trabajador, modelo, modalidad, null,
                "10", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(1));

        assertThatThrownBy(() -> pagoService.registrarTrabajo(
                trabajador.getIdTrabajador(), tarifa.getIdTarifa(), new BigDecimal("1.5"),
                LocalDate.now(), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pares completos");

        pagoService.registrarTrabajo(trabajador.getIdTrabajador(), tarifa.getIdTarifa(),
                new BigDecimal("2"), LocalDate.now(), null);
        assertThat(pagoService.totalSinLiquidar(trabajador.getIdTrabajador()))
                .isEqualByComparingTo("20.00");
    }

    @Test
    @DisplayName("9.13 Cambiar la tarifa en el mismo lote no vuelve a pagar cantidades ya contabilizadas")
    void cambiarTarifaMismoLoteNoRepaga() {
        Area area = crearArea("Producción");
        Usuario usuario = crearUsuario();
        Trabajador trabajador = crearTrabajador(area, "T-010");
        Modelo modelo = crearModelo("TARIFA-CAMBIA");
        Talla talla = crearTalla("39", 1);
        Color color = crearColor("Negro");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-TARIFA-CAMBIA");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-TARIFA-CAMBIA", "5");
        FichaTecnica ficha = crearFicha(modelo, material, "0.5", "0", "0");
        OrdenProduccion orden = crearOrden(usuario, null, modelo, variante, ficha, 24);
        LoteProduccion lote = crearLote(primerDetalle(orden), 24, "EN_PRODUCCION");

        ModalidadPago modalidad = crearModalidad("POR_PAR");
        TarifaTrabajador tarifa10 = crearTarifa(trabajador, modelo, modalidad, null,
                "10", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(5));
        TarifaTrabajador tarifa12 = crearTarifa(trabajador, modelo, modalidad, null,
                "12", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(1));

        PagoTrabajadorService.ResultadoAvance primera = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa10.getIdTarifa(), lote.getIdLote(),
                modelo.getIdModelo(), null, 12, 12, 12, 0, 0, LocalDate.now(), "Con tarifa 10");
        assertThat(primera.montoDelta()).isEqualByComparingTo("120.00");

        PagoTrabajadorService.ResultadoAvance sinCambios = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa12.getIdTarifa(), lote.getIdLote(),
                modelo.getIdModelo(), null, 12, 12, 12, 0, 0, LocalDate.now(), "Cambio de tarifa sin más pares");
        assertThat(sinCambios.montoDelta()).isEqualByComparingTo("0.00");
        assertThat(sinCambios.montoTotal()).isEqualByComparingTo("120.00");

        PagoTrabajadorService.ResultadoAvance segundaDocena = pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), tarifa12.getIdTarifa(), lote.getIdLote(),
                modelo.getIdModelo(), null, 24, 24, 24, 0, 0, LocalDate.now(), "Segunda docena");
        assertThat(segundaDocena.montoDelta()).isEqualByComparingTo("144.00");
        assertThat(segundaDocena.montoTotal()).isEqualByComparingTo("264.00");
        assertThat(segundaDocena.registro().getMontoGenerado()).isEqualByComparingTo("264.00");
        assertThat(segundaDocena.registro().getTarifaMonto()).isEqualByComparingTo("12");
        assertThat(segundaDocena.registro().getAvances()).hasSize(2);
        assertThat(segundaDocena.registro().getAvances().get(1).getTarifaMonto())
                .isEqualByComparingTo("12");
        assertThat(pagoService.totalSinLiquidar(trabajador.getIdTrabajador()))
                .isEqualByComparingTo("264.00");
    }

    @Test
    @DisplayName("9.14 Una tarifa vencida no se puede usar para un avance")
    void tarifaVencidaNoSeUsa() {
        Area area = crearArea("Producción");
        Usuario usuario = crearUsuario();
        Trabajador trabajador = crearTrabajador(area, "T-011");
        Modelo modelo = crearModelo("TARIFA-VENCIDA");
        Talla talla = crearTalla("40", 2);
        Color color = crearColor("Azul");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-TARIFA-VENCIDA");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-TARIFA-VENCIDA", "5");
        FichaTecnica ficha = crearFicha(modelo, material, "0.5", "0", "0");
        OrdenProduccion orden = crearOrden(usuario, null, modelo, variante, ficha, 12);
        LoteProduccion lote = crearLote(primerDetalle(orden), 12, "EN_PRODUCCION");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        TarifaTrabajador vencida = crearTarifa(trabajador, modelo, modalidad, null,
                "10", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(10));
        vencida.setFechaFin(LocalDate.now().minusDays(1));
        tarifaRepo.saveAndFlush(vencida);

        assertThatThrownBy(() -> pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), vencida.getIdTarifa(), lote.getIdLote(),
                modelo.getIdModelo(), null, 5, 5, 5, 0, 0, LocalDate.now(), "Tarifa vencida"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("vencida");
        assertThat(registroRepo.findAll()).isEmpty();
    }

    @Test
    @DisplayName("9.15 Una tarifa de otra etapa no se puede aplicar al lote")
    void tarifaDeOtraEtapaNoSeUsa() {
        Area area = crearArea("Producción");
        Usuario usuario = crearUsuario();
        Trabajador trabajador = crearTrabajador(area, "T-012");
        Modelo modelo = crearModelo("TARIFA-ETAPA");
        Talla talla = crearTalla("41", 3);
        Color color = crearColor("Rojo");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-TARIFA-ETAPA");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-TARIFA-ETAPA", "5");
        FichaTecnica ficha = crearFicha(modelo, material, "0.5", "0", "0");
        List<EtapaProduccion> etapas = crearEtapasEstandar();
        OrdenProduccion orden = crearOrden(usuario, null, modelo, variante, ficha, 12);
        LoteProduccion lote = crearLote(primerDetalle(orden), 12, "EN_PRODUCCION");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        TarifaTrabajador deCorte = crearTarifa(trabajador, modelo, modalidad, etapas.get(0),
                "10", basePar(), CalculoPagoTrabajo.TIPO_TRABAJADOS,
                CalculoPagoTrabajo.REGLA_FRACCION_EXACTA, "SEMANAL", LocalDate.now().minusDays(1));

        assertThatThrownBy(() -> pagoService.registrarAvanceLote(
                trabajador.getIdTrabajador(), deCorte.getIdTarifa(), lote.getIdLote(),
                modelo.getIdModelo(), etapas.get(1).getIdEtapa(), 5, 5, 5, 0, 0,
                LocalDate.now(), "Etapa incorrecta"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no corresponde a la etapa");
    }

    @Test
    @DisplayName("9.16 Dos trabajadores en los mismos 12 pares no duplican el divisor del costo real")
    void dosTrabajadoresMismosParesNoDuplicanCosto() {
        Area area = crearArea("Producción");
        Usuario usuario = crearUsuario();
        Trabajador uno = crearTrabajador(area, "T-013");
        Trabajador dos = crearTrabajador(area, "T-014");
        Modelo modelo = crearModelo("DOS-TRABAJADORES");
        Talla talla = crearTalla("42", 4);
        Color color = crearColor("Verde");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-DOS-TRABAJADORES");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-DOS-TRABAJADORES", "10");
        FichaTecnica ficha = crearFicha(modelo, material, "0.5", "5", "1");
        OrdenProduccion orden = crearOrden(usuario, null, modelo, variante, ficha, 12);
        LoteProduccion lote = crearLote(primerDetalle(orden), 12, "EN_PRODUCCION");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        TarifaTrabajador tarifaUno = crearTarifa(uno, modelo, modalidad, null, "10", basePar(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_FRACCION_EXACTA,
                "SEMANAL", LocalDate.now().minusDays(1));
        TarifaTrabajador tarifaDos = crearTarifa(dos, modelo, modalidad, null, "10", basePar(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_FRACCION_EXACTA,
                "SEMANAL", LocalDate.now().minusDays(1));

        pagoService.registrarAvanceLote(uno.getIdTrabajador(), tarifaUno.getIdTarifa(),
                lote.getIdLote(), modelo.getIdModelo(), null, 12, 12, 12, 0, 0,
                LocalDate.now(), "Trabajador uno");
        pagoService.registrarAvanceLote(dos.getIdTrabajador(), tarifaDos.getIdTarifa(),
                lote.getIdLote(), modelo.getIdModelo(), null, 12, 12, 12, 0, 0,
                LocalDate.now(), "Trabajador dos");

        PagoTrabajadorService.CostoManoObraModelo real =
                pagoService.calcularCostoManoObraModelo(modelo.getIdModelo());
        assertThat(real.real()).isTrue();
        assertThat(real.registrosUsados()).isEqualTo(2);
        // 120 + 120 pagados por dos trabajadores sobre los mismos 12 pares = 20/par,
        // no 240/24 = 10/par.
        assertThat(real.costoPorPar()).isEqualByComparingTo("20");
        FichaTecnica activa = fichaService.buscarActivaPorModelo(modelo.getIdModelo()).orElseThrow();
        assertThat(activa.getCostoManoObraEfectivoPorPar()).isEqualByComparingTo("20");
    }

    @Test
    @DisplayName("9.17 La mano de obra real solo se aplica a la ficha activa")
    void costoRealNoSeAplicaAVersionesAnteriores() {
        Area area = crearArea("Producción");
        Trabajador trabajador = crearTrabajador(area, "T-015");
        Modelo modelo = crearModelo("FICHA-VERSIONES");
        ModalidadPago modalidad = crearModalidad("POR_PAR");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-FICHA-VERSIONES", "10");
        FichaTecnica versionUno = crearFicha(modelo, material, "0.5", "5", "1");
        Integer idVersionUno = versionUno.getIdFicha();

        fichaService.guardarNuevaVersion(modelo.getIdModelo(), "Versión dos",
                new BigDecimal("5"), new BigDecimal("1"),
                List.of(material.getIdMaterial()), List.of(new BigDecimal("0.5")), List.of("PAR"));
        crearTarifa(trabajador, modelo, modalidad, null, "6", basePar(),
                CalculoPagoTrabajo.TIPO_TRABAJADOS, CalculoPagoTrabajo.REGLA_FRACCION_EXACTA,
                "SEMANAL", LocalDate.now().minusDays(1));
        pagoService.registrarTrabajoPorModelo(trabajador.getIdTrabajador(), modelo.getIdModelo(),
                null, 12, 12, 12, 0, 0, LocalDate.now(), null);

        FichaTecnica anterior = fichaService.buscarPorId(idVersionUno).orElseThrow();
        assertThat(anterior.isCostoManoObraRealDisponible()).isFalse();
        assertThat(anterior.getCostoManoObraEfectivoPorPar()).isEqualByComparingTo("5");

        FichaTecnica activa = fichaService.buscarActivaPorModelo(modelo.getIdModelo()).orElseThrow();
        assertThat(activa.isCostoManoObraRealDisponible()).isTrue();
        assertThat(activa.getCostoManoObraEfectivoPorPar()).isEqualByComparingTo("6");
    }
}
