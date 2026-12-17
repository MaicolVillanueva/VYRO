package com.vyro.app;

import com.vyro.app.entity.FichaTecnica;
import com.vyro.app.entity.InventarioMaterial;
import com.vyro.app.entity.Material;
import com.vyro.app.entity.Modelo;
import com.vyro.app.entity.UnidadMedida;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class FichasWebRenderTest extends IntegracionBaseTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(username = "admin", roles = {"ADMINISTRADOR"})
    @DisplayName("GET /fichas renderiza plantilla sin errores y muestra calculadora")
    void fichasRenderiza() throws Exception {
        mockMvc.perform(get("/fichas"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(content().string(containsString("Calculadora de Materiales")))
                .andExpect(content().string(containsString("name=\"simCantidad\"")))
                .andExpect(content().string(containsString("name=\"simBase\"")));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMINISTRADOR"})
    @DisplayName("GET /fichas con simPares legado renderiza y mantiene 100 PAR en formulario")
    void fichasLegacySimParesRenderiza() throws Exception {
        Modelo modelo = crearModelo("WEB-LEG");
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material cuero = crearMaterial(und, "MAT-WEB-1", "10.00000000");
        crearInventarioMaterial(cuero, "500");
        fichaService.guardarNuevaVersion(modelo.getIdModelo(), "Ficha web", new BigDecimal("10.00"), new BigDecimal("2.50"),
                List.of(cuero.getIdMaterial()), List.of(new BigDecimal("2.00000000")), List.of("PAR"));

        mockMvc.perform(get("/fichas")
                        .param("simModeloId", String.valueOf(modelo.getIdModelo()))
                        .param("simPares", "100"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attribute("simCantidad", new BigDecimal("100")))
                .andExpect(model().attribute("simBase", "PAR"))
                .andExpect(content().string(containsString("Detalle de Materiales Requeridos")))
                .andExpect(content().string(containsString("Costo total")));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMINISTRADOR"})
    @DisplayName("GET /fichas con stock insuficiente renderiza mensaje parcial sin error Thymeleaf")
    void fichasStockInsuficienteRenderiza() throws Exception {
        Modelo modelo = crearModelo("WEB-PARC");
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material cuero = crearMaterial(und, "MAT-WEB-2", "10.00000000");
        crearInventarioMaterial(cuero, "5"); // insuficiente para 100 pares
        fichaService.guardarNuevaVersion(modelo.getIdModelo(), "Ficha web", new BigDecimal("0.00"), new BigDecimal("0.00"),
                List.of(cuero.getIdMaterial()), List.of(new BigDecimal("2.00000000")), List.of("PAR"));

        mockMvc.perform(get("/fichas")
                        .param("simModeloId", String.valueOf(modelo.getIdModelo()))
                        .param("simCantidad", "100")
                        .param("simBase", "PAR"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attributeExists("simulacion"))
                .andExpect(model().attributeDoesNotExist("errorSimulacion"))
                .andExpect(content().string(containsString("Stock parcial: puedes fabricar")))
                .andExpect(content().string(containsString("Quedar")))
                .andExpect(content().string(containsString("Material que limita")));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMINISTRADOR"})
    @DisplayName("GET /fichas con cantidad invalida muestra error sin 500")
    void fichasCantidadInvalidaRenderiza() throws Exception {
        Modelo modelo = crearModelo("WEB-INV");
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material cuero = crearMaterial(und, "MAT-WEB-3", "10.00000000");
        crearInventarioMaterial(cuero, "100");
        fichaService.guardarNuevaVersion(modelo.getIdModelo(), "Ficha web", new BigDecimal("0.00"), new BigDecimal("0.00"),
                List.of(cuero.getIdMaterial()), List.of(new BigDecimal("1.00000000")), List.of("PAR"));

        mockMvc.perform(get("/fichas")
                        .param("simModeloId", String.valueOf(modelo.getIdModelo()))
                        .param("simCantidad", "-1")
                        .param("simBase", "PAR"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attributeExists("errorSimulacion"))
                .andExpect(content().string(containsString("debe ser mayor a cero")));
    }
}
