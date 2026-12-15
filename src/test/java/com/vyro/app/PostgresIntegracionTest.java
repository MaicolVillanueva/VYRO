package com.vyro.app;

import com.vyro.app.entity.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flujo clave contra PostgreSQL real, con las migraciones Flyway aplicadas y
 * Hibernate validando el mapeo (ddl-auto=validate). Se ejecuta en CI y en
 * local cuando SPRING_DATASOURCE_URL apunta a PostgreSQL.
 */
@ActiveProfiles({"test", "ci"})
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = "jdbc:postgresql.*")
class PostgresIntegracionTest extends IntegracionBaseTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Flyway V1-V6, columnas nuevas y flujo ficha/pedido/reserva/venta en PostgreSQL")
    void flujoClaveEnPostgresql() {
        List<String> versiones = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = true ORDER BY installed_rank",
                String.class);
        assertThat(versiones).contains("1", "2", "3", "4", "5", "6");

        Integer columnasAvance = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.columns "
                        + "WHERE table_name = 'registro_trabajo_avance' "
                        + "AND column_name IN ('id_tarifa', 'tarifa_monto', 'base_calculo', "
                        + "'tipo_cantidad_pago', 'regla_fraccion')",
                Integer.class);
        assertThat(columnasAvance).isEqualTo(5);

        Integer columnasReserva = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.columns "
                        + "WHERE table_name = 'reserva_stock_producto' "
                        + "AND column_name IN ('id_reserva', 'id_detalle_pedido', 'id_variante', "
                        + "'cantidad', 'estado')",
                Integer.class);
        assertThat(columnasReserva).isEqualTo(5);

        String sufijo = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Usuario usuario = crearUsuario("pgadmin" + sufijo, "pgadmin" + sufijo + "@vyro.local",
                "PGROL" + sufijo);
        Cliente cliente = crearCliente("PG-" + sufijo);
        Modelo modelo = crearModelo("PG-" + sufijo);
        Talla talla = crearTalla("44-" + sufijo, 1);
        Color color = crearColor("Verde-" + sufijo);
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PG-" + sufijo);
        crearInventarioProducto(variante, 10);

        UnidadMedida unidad = crearUnidad("Unidad-" + sufijo, "u" + sufijo);
        Material material = crearMaterial(unidad, "MAT-PG-" + sufijo, "10");
        crearInventarioMaterial(material, "100");
        FichaTecnica ficha = crearFicha(modelo, material, "2", "5", "1", "DOCENA");
        assertThat(ficha.getCostoMaterialesPorDocena()).isEqualByComparingTo("20.00");
        assertThat(ficha.getCostoMaterialesPorPar()).isEqualByComparingTo("1.66666667");

        pedidoService.crearPedido(cliente.getIdCliente(), LocalDate.now().plusDays(3), null,
                List.of(variante.getIdVariante()), List.of(5),
                List.of(new BigDecimal("20")), List.of("PAR"), usuario.getNombreUsuario());
        Pedido pedido = pedidoRepo.findByClienteIdClienteOrderByFechaPedidoDesc(cliente.getIdCliente())
                .get(0);
        DetallePedido detalle = pedido.getDetalles().get(0);
        assertThat(reservaService.reservadoActivoDetalle(detalle.getIdDetallePedido())).isEqualTo(5);

        ventaService.registrarVenta(cliente.getIdCliente(), pedido.getIdPedido(), "CONTADO", null,
                "EFECTIVO", BigDecimal.ZERO, null, false,
                List.of(variante.getIdVariante()), List.of(5),
                List.of(new BigDecimal("20")), List.of("PAR"), usuario.getNombreUsuario());

        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(5);
        assertThat(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow().getEstado())
                .isEqualTo("ENTREGADO");
        assertThat(reservaService.reservadoActivoDetalle(detalle.getIdDetallePedido())).isZero();
        assertThat(ventaRepo.findByClienteIdClienteAndEstadoOrderByFechaDesc(
                cliente.getIdCliente(), "ACTIVA")).hasSize(1);
    }
}
