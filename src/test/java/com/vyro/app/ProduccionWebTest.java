package com.vyro.app;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Prueba web sin @Transactional: verifica que las vistas rendericen con
 * open-in-view=false y sin LazyInitializationException.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProduccionWebTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    @DisplayName("GET /produccion renderiza sin LazyInitializationException")
    void produccionRenderiza() throws Exception {
        mockMvc.perform(get("/produccion"))
                .andExpect(status().isOk())
                .andExpect(view().name("produccion"))
                .andExpect(model().attributeExists("pedidosAtencion", "ordenes", "lotes", "maxProducible"));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    @DisplayName("GET /fichas renderiza la pantalla de receta")
    void fichasRenderiza() throws Exception {
        mockMvc.perform(get("/fichas"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attributeExists("fichas", "modelos", "simBase"));
    }
}
