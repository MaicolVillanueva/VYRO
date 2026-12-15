package com.vyro.app;

import com.vyro.app.entity.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba de concurrencia real: dos transacciones intentan vender el mismo SKU
 * al mismo tiempo. El bloqueo pesimista del inventario debe impedir que ambas
 * descuenten stock y sobrevendan.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:vyro_concurrencia;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
                + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class InventarioConcurrenciaTest extends IntegracionBaseTest {

    private Usuario usuario;
    private Cliente cliente;
    private ProductoVariante variante;

    @BeforeAll
    void prepararDatos() {
        usuario = crearUsuario("concadmin", "concadmin@vyro.local", "ADMIN");
        cliente = crearCliente("CONC-001");
        Modelo modelo = crearModelo("CONCURRENCIA");
        Talla talla = crearTalla("43", 1);
        Color color = crearColor("Azul");
        variante = crearVariante(modelo, talla, color, "SKU-CONC-001");
        crearInventarioProducto(variante, 10);
    }

    @Test
    @DisplayName("Dos ventas concurrentes de 6 pares no sobrevenden un stock de 10")
    void dosVentasConcurrentesNoSobrevenden() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch inicio = new CountDownLatch(1);
        Callable<Boolean> venta = () -> {
            inicio.await(5, TimeUnit.SECONDS);
            try {
                ventaService.registrarVenta(
                        cliente.getIdCliente(), null, "CONTADO", null, "EFECTIVO",
                        BigDecimal.ZERO, null, false,
                        List.of(variante.getIdVariante()), List.of(6),
                        List.of(new BigDecimal("20")), List.of("PAR"),
                        usuario.getNombreUsuario());
                return true;
            } catch (RuntimeException ex) {
                return false;
            }
        };

        Future<Boolean> primera = pool.submit(venta);
        Future<Boolean> segunda = pool.submit(venta);
        inicio.countDown();
        boolean resultadoPrimera = primera.get(20, TimeUnit.SECONDS);
        boolean resultadoSegunda = segunda.get(20, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertThat(List.of(resultadoPrimera, resultadoSegunda))
                .containsExactlyInAnyOrder(true, false);
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(4);
        assertThat(ventaRepo.findAll()).hasSize(1);
    }
}
