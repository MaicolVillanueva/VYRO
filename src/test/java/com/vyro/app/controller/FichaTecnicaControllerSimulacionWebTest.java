package com.vyro.app.controller;

import com.vyro.app.service.CatalogoService;
import com.vyro.app.service.FichaTecnicaService;
import com.vyro.app.service.MaterialService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.View;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FichaTecnicaControllerSimulacionWebTest {

    private FichaTecnicaService fichaService;
    private CatalogoService catalogoService;
    private MaterialService materialService;
    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        fichaService = mock(FichaTecnicaService.class);
        catalogoService = mock(CatalogoService.class);
        materialService = mock(MaterialService.class);
        when(fichaService.listarTodas()).thenReturn(List.of());
        when(fichaService.listarActivas()).thenReturn(List.of());
        when(catalogoService.listarModelosActivos()).thenReturn(List.of());
        when(materialService.listarMaterialesActivos()).thenReturn(List.of());
        View dummyView = (model, request, response) -> { };
        mockMvc = MockMvcBuilders.standaloneSetup(new FichaTecnicaController(fichaService, catalogoService, materialService))
                .setSingleView(dummyView)
                .build();
    }

    @Test
    @DisplayName("Caso 1: simCantidad=100 PAR simula 100 pares y mantiene formulario")
    void caso1_100Pares() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString())).thenReturn(null);

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "100").param("simBase", "PAR"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attribute("simCantidad", new BigDecimal("100")))
                .andExpect(model().attribute("simBase", "PAR"));

        verify(fichaService).simularProduccion(eq(1), eq(new BigDecimal("100")), eq("PAR"));
    }

    @Test
    @DisplayName("Caso 2: simCantidad=12 PAR simula 12 pares")
    void caso2_12Pares() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString())).thenReturn(null);

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "12").param("simBase", "PAR"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("simCantidad", new BigDecimal("12")))
                .andExpect(model().attribute("simBase", "PAR"));

        verify(fichaService).simularProduccion(eq(1), eq(new BigDecimal("12")), eq("PAR"));
    }

    @Test
    @DisplayName("Caso 3: simCantidad=1 DOCENA simula 1 docena y mantiene unidad")
    void caso3_1Docena() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString())).thenReturn(null);

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "1").param("simBase", "DOCENA"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("simCantidad", new BigDecimal("1")))
                .andExpect(model().attribute("simBase", "DOCENA"));

        verify(fichaService).simularProduccion(eq(1), eq(new BigDecimal("1")), eq("DOCENA"));
    }

    @Test
    @DisplayName("Caso 4: simCantidad=0.5 DOCENA simula media docena")
    void caso4_mediaDocena() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString())).thenReturn(null);

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "0.5").param("simBase", "DOCENA"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("simCantidad", new BigDecimal("0.5")))
                .andExpect(model().attribute("simBase", "DOCENA"));

        verify(fichaService).simularProduccion(eq(1), eq(new BigDecimal("0.5")), eq("DOCENA"));
    }

    @Test
    @DisplayName("Caso 5: simPares legado=100 sin simCantidad interpreta 100 pares")
    void caso5_legacySimPares() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString())).thenReturn(null);

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simPares", "100"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("simCantidad", new BigDecimal("100")))
                .andExpect(model().attribute("simBase", "PAR"));

        verify(fichaService).simularProduccion(eq(1), eq(new BigDecimal("100")), eq("PAR"));
    }

    @Test
    @DisplayName("Caso simultaneo: simCantidad tiene prioridad sobre simPares legado")
    void casoSimultaneo_priorizaSimCantidad() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString())).thenReturn(null);

        mockMvc.perform(get("/fichas")
                        .param("simModeloId", "1")
                        .param("simCantidad", "2")
                        .param("simBase", "DOCENA")
                        .param("simPares", "100"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("simCantidad", new BigDecimal("2")))
                .andExpect(model().attribute("simBase", "DOCENA"));

        verify(fichaService).simularProduccion(eq(1), eq(new BigDecimal("2")), eq("DOCENA"));
    }

    @Test
    @DisplayName("Caso 6: cantidad invalida muestra errorSimulacion sin 500")
    void caso6_invalida() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString()))
                .thenThrow(new IllegalArgumentException("La cantidad debe ser mayor a cero."));

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "0").param("simBase", "PAR"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attribute("errorSimulacion", "La cantidad debe ser mayor a cero."))
                .andExpect(model().attribute("simCantidad", new BigDecimal("0")))
                .andExpect(model().attribute("simBase", "PAR"));
    }

    @Test
    @DisplayName("Caso 6b: docena fraccionaria invalida muestra error comprensible")
    void caso6b_docenaFraccionariaInvalida() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString()))
                .thenThrow(new IllegalArgumentException("La cantidad en docenas debe equivaler a un numero entero de pares (por ejemplo, 0.5 docenas = 6 pares)."));

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "0.3").param("simBase", "DOCENA"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attributeExists("errorSimulacion"))
                .andExpect(model().attribute("simCantidad", new BigDecimal("0.3")))
                .andExpect(model().attribute("simBase", "DOCENA"));
    }

    @Test
    @DisplayName("Caso 6c: cantidad negativa muestra error comprensible")
    void caso6c_negativa() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString()))
                .thenThrow(new IllegalArgumentException("La cantidad a simular debe ser mayor a cero."));

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "-5").param("simBase", "PAR"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attribute("errorSimulacion", "La cantidad a simular debe ser mayor a cero."))
                .andExpect(model().attribute("simCantidad", new BigDecimal("-5")));
    }

    @Test
    @DisplayName("Caso 6d: pares fraccionarios muestra error comprensible")
    void caso6d_paresFraccionarios() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString()))
                .thenThrow(new IllegalArgumentException("La cantidad en pares debe ser un numero entero."));

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "1.5").param("simBase", "PAR"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attributeExists("errorSimulacion"))
                .andExpect(model().attribute("simCantidad", new BigDecimal("1.5")))
                .andExpect(model().attribute("simBase", "PAR"));
    }

    @Test
    @DisplayName("Caso 6e: cantidad demasiado grande muestra error comprensible")
    void caso6e_demasiadoGrande() throws Exception {
        when(fichaService.simularProduccion(eq(1), any(BigDecimal.class), anyString()))
                .thenThrow(new IllegalArgumentException("La cantidad solicitada es demasiado grande."));

        mockMvc.perform(get("/fichas").param("simModeloId", "1").param("simCantidad", "999999999999").param("simBase", "PAR"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attributeExists("errorSimulacion"));
    }
}
