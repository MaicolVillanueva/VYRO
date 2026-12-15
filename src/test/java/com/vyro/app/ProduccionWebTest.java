package com.vyro.app;

import com.vyro.app.entity.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Prueba web sin transacción de test: verifica que las vistas rendericen con
 * open-in-view=false, con datos reales y sin LazyInitializationException.
 * Usa una base H2 separada para no contaminar las pruebas de integración.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:vyro_web;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
                + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ProduccionWebTest extends IntegracionBaseTest {

    @org.springframework.beans.factory.annotation.Autowired
    MockMvc mockMvc;

    @BeforeAll
    void prepararDatos() {
        Usuario usuario = crearUsuario("webadmin", "webadmin@vyro.local", "ADMIN");
        Cliente cliente = crearCliente("WEB-001");
        Modelo modelo = crearModelo("WEB");
        Talla talla = crearTalla("40", 1);
        Color color = crearColor("Negro");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-WEB-001");
        crearInventarioProducto(variante, 3);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-WEB-001", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "2", "5", "1", "DOCENA");
        pedidoService.crearPedido(cliente.getIdCliente(), LocalDate.now().plusDays(5), null,
                List.of(variante.getIdVariante()), List.of(5),
                List.of(new BigDecimal("20")), List.of("PAR"),
                usuario.getNombreUsuario());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    @DisplayName("GET /produccion renderiza con pedidos reales y sin LazyInitializationException")
    void produccionRenderiza() throws Exception {
        mockMvc.perform(get("/produccion"))
                .andExpect(status().isOk())
                .andExpect(view().name("produccion"))
                .andExpect(model().attributeExists("pedidosAtencion", "ordenes", "lotes", "maxProducible"))
                .andExpect(model().attribute("pedidosAtencion", hasSize(1)))
                .andExpect(content().string(containsString("SKU-WEB-001")));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    @DisplayName("GET /fichas renderiza la receta con costos por docena y por par")
    void fichasRenderiza() throws Exception {
        mockMvc.perform(get("/fichas"))
                .andExpect(status().isOk())
                .andExpect(view().name("fichas"))
                .andExpect(model().attributeExists("fichas", "modelos", "simBase"))
                .andExpect(model().attribute("fichas", hasSize(1)))
                .andExpect(content().string(containsString("Por docena")))
                .andExpect(content().string(containsString("Por par")));
    }
}
