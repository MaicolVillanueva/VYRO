package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.service.FichaTecnicaService;
import com.vyro.app.service.ReservaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mejora 10: pedidos, reservas físicas, órdenes por faltantes, lotes,
 * materiales, calidad y receta por par/docena.
 */
class Mejora10InventarioReservasTest extends IntegracionBaseTest {

    @Test
    @DisplayName("10.1 Un pedido se registra sin stock y sin ficha técnica")
    void pedidoSeRegistraSinStockNiFicha() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-001");
        Modelo modelo = crearModelo("PEDIDO-SIN-FICHA");
        Talla talla = crearTalla("39", 1);
        Color color = crearColor("Blanco");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-001");

        Pedido pedido = crearPedido(cliente, usuario, variante, 12);

        assertThat(pedido.getIdPedido()).isNotNull();
        assertThat(pedido.getEstado()).isEqualTo("PENDIENTE");
        assertThat(pedido.getEstadoAtencion()).isEqualTo(ReservaService.ATENCION_FALTA_FICHA);
        assertThat(pedido.getDetalles()).hasSize(1);
        assertThat(pedido.getDetalles().get(0).getCantidad()).isEqualTo(12);
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())).isEmpty();
        assertThat(fichaRepo.findFirstByModeloIdModeloAndEstadoTrueOrderByVersionDesc(
                modelo.getIdModelo())).isEmpty();
    }

    @Test
    @DisplayName("10.2 Sin ficha técnica no se puede iniciar la fabricación")
    void sinFichaNoSePuedeIniciarFabricacion() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-002");
        Modelo modelo = crearModelo("SIN-FICHA-ORDEN");
        Talla talla = crearTalla("40", 2);
        Color color = crearColor("Negro");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-002");
        Pedido pedido = crearPedido(cliente, usuario, variante, 12);

        assertThatThrownBy(() -> produccionService.crearOrdenDesdePedido(
                pedido.getIdPedido(), "Sin ficha", usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ficha técnica activa");
        assertThat(ordenRepo.findByPedidoIdPedidoAndEstadoNotInOrderByFechaCreacionDesc(
                pedido.getIdPedido(), List.of("COMPLETADA", "CANCELADA"))).isEmpty();
    }

    @Test
    @DisplayName("10.3 La reserva no descuenta stock y distingue físico, reservado y disponible")
    void reservaNoDescuentaStockYExponeSaldos() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-003");
        Modelo modelo = crearModelo("RESERVA-SALDOS");
        Talla talla = crearTalla("41", 3);
        Color color = crearColor("Azul");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-003");
        crearInventarioProducto(variante, 5);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-003", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");

        Pedido pedido = crearPedido(cliente, usuario, variante, 12);
        ReservaService.PedidoAtencion atencion = atencionDe(pedido);

        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(5);
        assertThat(atencion.totalReservado()).isEqualTo(5);
        assertThat(atencion.totalPorProducir()).isEqualTo(7);
        assertThat(atencion.estadoAtencion()).isEqualTo(ReservaService.ATENCION_PARCIAL);
        assertThat(atencion.lineas()).hasSize(1);

        ReservaService.LineaAtencion linea = atencion.lineas().get(0);
        assertThat(linea.stockFisico()).isEqualTo(5);
        assertThat(linea.reservado()).isEqualTo(5);
        assertThat(linea.reservadoTotal()).isEqualTo(5);
        assertThat(linea.disponible()).isZero();
        assertThat(linea.porProducir()).isEqualTo(7);
        assertThat(linea.isReservada()).isFalse();
        assertThat(reservaRepo.findByEstadoOrderByIdReservaAsc(ReservaStockProducto.ESTADO_ACTIVA))
                .hasSize(1);
    }

    @Test
    @DisplayName("10.4 Un segundo pedido no reserva stock ya comprometido")
    void segundoPedidoNoReservaStockComprometido() {
        Usuario usuario = crearUsuario();
        Cliente clienteA = crearCliente("PED-004A");
        Cliente clienteB = crearCliente("PED-004B");
        Modelo modelo = crearModelo("SEGUNDO-PEDIDO");
        Talla talla = crearTalla("42", 4);
        Color color = crearColor("Rojo");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-004");
        crearInventarioProducto(variante, 5);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-004", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");

        Pedido primero = crearPedido(clienteA, usuario, variante, 5);
        Pedido segundo = crearPedido(clienteB, usuario, variante, 5);

        ReservaService.PedidoAtencion atencionPrimero = atencionDe(primero);
        ReservaService.PedidoAtencion atencionSegundo = atencionDe(segundo);

        assertThat(atencionPrimero.totalReservado()).isEqualTo(5);
        assertThat(atencionPrimero.estadoAtencion()).isEqualTo(ReservaService.ATENCION_LISTO);
        assertThat(atencionSegundo.totalReservado()).isZero();
        assertThat(atencionSegundo.totalPorProducir()).isEqualTo(5);
        assertThat(atencionSegundo.lineas().get(0).disponible()).isZero();
        assertThat(atencionSegundo.estadoAtencion()).isEqualTo(ReservaService.ATENCION_PENDIENTE);
        assertThat(atencionSegundo.puedeGenerarOrden()).isTrue();
    }

    @Test
    @DisplayName("10.5 Cancelar libera reservas sin tocar el stock físico")
    void cancelarLiberaReservasSinTocarStock() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-005");
        Modelo modelo = crearModelo("CANCELAR");
        Talla talla = crearTalla("43", 5);
        Color color = crearColor("Verde");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-005");
        crearInventarioProducto(variante, 5);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-005", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");
        Pedido pedido = crearPedido(cliente, usuario, variante, 5);

        pedidoService.cambiarEstado(pedido.getIdPedido(), "CANCELADO");

        Pedido cancelado = pedidoRepo.findById(pedido.getIdPedido()).orElseThrow();
        assertThat(cancelado.getEstado()).isEqualTo("CANCELADO");
        assertThat(cancelado.getEstadoAtencion()).isEqualTo(ReservaService.ATENCION_CANCELADO);
        assertThat(reservaRepo.findByEstadoOrderByIdReservaAsc(ReservaStockProducto.ESTADO_ACTIVA))
                .isEmpty();
        assertThat(reservaRepo.findByEstadoOrderByIdReservaAsc(ReservaStockProducto.ESTADO_LIBERADA))
                .hasSize(1);
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(5);
    }

    @Test
    @DisplayName("10.6 Entregar descuenta stock y consume la reserva")
    void entregarDescuentaYConsumeReserva() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-006");
        Modelo modelo = crearModelo("ENTREGAR");
        Talla talla = crearTalla("44", 6);
        Color color = crearColor("Amarillo");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-006");
        crearInventarioProducto(variante, 12);
        Pedido pedido = crearPedido(cliente, usuario, variante, 12);

        pedidoService.entregarPedido(pedido.getIdPedido(), usuario.getNombreUsuario());

        Pedido entregado = pedidoRepo.findById(pedido.getIdPedido()).orElseThrow();
        assertThat(entregado.getEstado()).isEqualTo("ENTREGADO");
        assertThat(entregado.getEstadoAtencion()).isEqualTo(ReservaService.ATENCION_ENTREGADO);
        assertThat(entregado.getFechaEntregaReal()).isNotNull();
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isZero();
        assertThat(reservaRepo.findByEstadoOrderByIdReservaAsc(ReservaStockProducto.ESTADO_ACTIVA))
                .isEmpty();
        assertThat(reservaRepo.findByEstadoOrderByIdReservaAsc(ReservaStockProducto.ESTADO_CONSUMIDA))
                .hasSize(1);
    }

    @Test
    @DisplayName("10.7 La cola de atención muestra pendientes y excluye entregados/cancelados")
    void colaExcluyePedidosTerminales() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-007");
        Modelo modelo = crearModelo("COLA");
        Talla talla = crearTalla("45", 7);
        Color color = crearColor("Gris");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-007");
        crearInventarioProducto(variante, 10);
        Pedido entregado = crearPedido(cliente, usuario, variante, 1);
        Pedido cancelado = crearPedido(cliente, usuario, variante, 1);
        Pedido pendiente = crearPedido(cliente, usuario, variante, 1);

        pedidoService.entregarPedido(entregado.getIdPedido(), usuario.getNombreUsuario());
        pedidoService.cambiarEstado(cancelado.getIdPedido(), "CANCELADO");

        List<ReservaService.PedidoAtencion> cola = reservaService.listarPedidosPorAtender();
        assertThat(cola).extracting(ReservaService.PedidoAtencion::idPedido)
                .contains(pendiente.getIdPedido())
                .doesNotContain(entregado.getIdPedido(), cancelado.getIdPedido());
    }

    @Test
    @DisplayName("10.8 La orden desde pedido solo incluye faltantes después de reservar")
    void ordenDesdePedidoSoloPorFaltante() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-008");
        Modelo modelo = crearModelo("SOLO-FALTANTE");
        Talla talla = crearTalla("38", 8);
        Color color = crearColor("Marrón");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-008");
        crearInventarioProducto(variante, 4);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-008", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");
        Pedido pedido = crearPedido(cliente, usuario, variante, 10);

        produccionService.crearOrdenDesdePedido(pedido.getIdPedido(), null, usuario.getNombreUsuario());

        OrdenProduccion orden = ordenActiva(pedido);
        assertThat(orden.getEstado()).isEqualTo("PENDIENTE");
        assertThat(orden.getDetalles()).hasSize(1);
        assertThat(orden.getDetalles().get(0).getCantidadSolicitada()).isEqualTo(6);
        assertThat(orden.getDetalles().get(0).getCantidadPendiente()).isEqualTo(6);
        assertThat(reservaService.reservadoActivoDetalle(
                pedido.getDetalles().get(0).getIdDetallePedido())).isEqualTo(4);

        Pedido actualizado = pedidoRepo.findById(pedido.getIdPedido()).orElseThrow();
        assertThat(actualizado.getEstado()).isEqualTo("EN_PRODUCCION");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo(ReservaService.ATENCION_PRODUCCION);
    }

    @Test
    @DisplayName("10.9 No se permite una segunda orden activa para el mismo pedido")
    void noPermiteOrdenActivaDuplicada() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-009");
        Modelo modelo = crearModelo("DUPLICADA");
        Talla talla = crearTalla("37", 9);
        Color color = crearColor("Celeste");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-009");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-009", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");
        Pedido pedido = crearPedido(cliente, usuario, variante, 8);

        produccionService.crearOrdenDesdePedido(pedido.getIdPedido(), null, usuario.getNombreUsuario());

        assertThatThrownBy(() -> produccionService.crearOrdenDesdePedido(
                pedido.getIdPedido(), null, usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ya tiene una orden de producción activa");
        assertThat(ordenRepo.findByPedidoIdPedidoAndEstadoNotInOrderByFechaCreacionDesc(
                pedido.getIdPedido(), List.of("COMPLETADA", "CANCELADA"))).hasSize(1);
    }

    @Test
    @DisplayName("10.10 La orden se crea aunque falten materiales; el lote queda bloqueado por capacidad")
    void ordenSeCreaAunqueFaltenMateriales() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-010");
        Modelo modelo = crearModelo("SIN-MATERIAL");
        Talla talla = crearTalla("36", 10);
        Color color = crearColor("Rosado");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-010");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-010", "10");
        // Sin inventario de material: no alcanza para producir.
        crearFicha(modelo, material, "0.5", "2", "1");
        Pedido pedido = crearPedido(cliente, usuario, variante, 12);

        produccionService.crearOrdenDesdePedido(pedido.getIdPedido(), null, usuario.getNombreUsuario());

        OrdenProduccion orden = ordenActiva(pedido);
        DetalleOrdenProduccion detalle = orden.getDetalles().get(0);
        List<RequerimientoMaterialOp> requerimientos = requerimientoRepo.findAll().stream()
                .filter(r -> r.getDetalleOp().getIdDetalleOp().equals(detalle.getIdDetalleOp()))
                .toList();
        assertThat(requerimientos).hasSize(1);
        assertThat(requerimientos.get(0).getCantidadRequerida()).isEqualByComparingTo("6.0");
        assertThat(requerimientos.get(0).getCantidadFaltante()).isEqualByComparingTo("6.0");
        assertThat(requerimientos.get(0).isSuficiente()).isFalse();
    }

    @Test
    @DisplayName("10.11 El lote bloquea cantidades mayores a la capacidad disponible")
    void loteBloqueaCapacidadDisponible() {
        Usuario usuario = crearUsuario();
        Modelo modelo = crearModelo("CAPACIDAD");
        Talla talla = crearTalla("35", 11);
        Color color = crearColor("Turquesa");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-011");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-011", "10");
        crearInventarioMaterial(material, "2.5");
        crearFicha(modelo, material, "0.5", "2", "1");
        crearEtapasEstandar();

        produccionService.crearOrdenManual(variante.getIdVariante(), 12, null, usuario.getNombreUsuario());
        DetalleOrdenProduccion detalle = ordenRepo.findAllByOrderByFechaCreacionDesc()
                .get(0).getDetalles().get(0);

        assertThatThrownBy(() -> produccionService.crearLoteParcial(
                detalle.getIdDetalleOp(), 6, null, usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("hasta 5 pares");
        assertThat(loteRepo.findAll()).isEmpty();
    }

    @Test
    @DisplayName("10.12 Los materiales se descuentan al entregar al lote y el consumo no se confirma dos veces")
    void materialesSeDescuentanAlEntregarAlLote() {
        Usuario usuario = crearUsuario();
        Modelo modelo = crearModelo("CONSUMO");
        Talla talla = crearTalla("34", 12);
        Color color = crearColor("Beige");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-012");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-012", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");
        crearEtapasEstandar();

        produccionService.crearOrdenManual(variante.getIdVariante(), 6, null, usuario.getNombreUsuario());
        DetalleOrdenProduccion detalle = ordenRepo.findAllByOrderByFechaCreacionDesc()
                .get(0).getDetalles().get(0);
        assertThat(inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial())
                .orElseThrow().getStockActual()).isEqualByComparingTo("100");

        produccionService.crearLoteParcial(detalle.getIdDetalleOp(), 6, null, usuario.getNombreUsuario());

        LoteProduccion lote = loteRepo.findAllByOrderByIdLoteDesc().get(0);
        assertThat(inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial())
                .orElseThrow().getStockActual()).isEqualByComparingTo("97");
        assertThat(lote.getConsumos()).hasSize(1);
        ConsumoMaterialLote consumo = lote.getConsumos().get(0);
        assertThat(consumo.getCantidadEntregada()).isEqualByComparingTo("3.0");
        assertThat(consumo.isConfirmado()).isFalse();

        produccionService.confirmarConsumoReal(lote.getIdLote(), List.of(consumo.getIdConsumo()),
                List.of(new BigDecimal("3.0")), List.of(BigDecimal.ZERO), null,
                usuario.getNombreUsuario());
        assertThat(inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial())
                .orElseThrow().getStockActual()).isEqualByComparingTo("97");
        assertThat(consumoRepo.findById(consumo.getIdConsumo()).orElseThrow().isConfirmado()).isTrue();

        assertThatThrownBy(() -> produccionService.confirmarConsumoReal(
                lote.getIdLote(), List.of(consumo.getIdConsumo()),
                List.of(new BigDecimal("3.0")), List.of(BigDecimal.ZERO), null,
                usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ya fue confirmado");
    }

    @Test
    @DisplayName("10.13 Calidad aprobada renueva reservas y deja el pedido listo")
    void calidadAprobadaRenuevaReservas() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-013");
        Modelo modelo = crearModelo("CALIDAD-OK");
        Talla talla = crearTalla("33", 13);
        Color color = crearColor("Vino");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-013");
        crearInventarioProducto(variante, 0);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-013", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");
        Pedido pedido = crearPedido(cliente, usuario, variante, 5);
        produccionService.crearOrdenDesdePedido(pedido.getIdPedido(), null, usuario.getNombreUsuario());

        OrdenProduccion orden = ordenActiva(pedido);
        DetalleOrdenProduccion detalle = orden.getDetalles().get(0);
        LoteProduccion lote = crearLote(detalle, 5, "CONTROL_CALIDAD");

        produccionService.registrarControlCalidad(lote.getIdLote(), 5, 0, 0, null,
                "Aprobado completo", usuario.getNombreUsuario());
        // En produccion la renovacion corre por listener AFTER_COMMIT/outbox; en test @Transactional se reserva el pedido en la tx actual.
        reservaService.reservarPedido(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow());

        Pedido actualizado = pedidoRepo.findById(pedido.getIdPedido()).orElseThrow();
        assertThat(actualizado.getEstado()).isEqualTo("LISTO");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo(ReservaService.ATENCION_LISTO);
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(5);
        assertThat(reservaService.reservadoActivoDetalle(
                actualizado.getDetalles().get(0).getIdDetallePedido())).isEqualTo(5);
        assertThat(ordenRepo.findById(orden.getIdOrdenProduccion()).orElseThrow().getEstado())
                .isEqualTo("COMPLETADA");
    }

    @Test
    @DisplayName("10.14 Calidad parcial mantiene el pedido en producción y libera solo lo aprobado")
    void calidadParcialMantienePedidoEnProduccion() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-014");
        Modelo modelo = crearModelo("CALIDAD-PARCIAL");
        Talla talla = crearTalla("32", 14);
        Color color = crearColor("Morado");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-014");
        crearInventarioProducto(variante, 0);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-014", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");
        Pedido pedido = crearPedido(cliente, usuario, variante, 10);
        produccionService.crearOrdenDesdePedido(pedido.getIdPedido(), null, usuario.getNombreUsuario());

        OrdenProduccion orden = ordenActiva(pedido);
        DetalleOrdenProduccion detalle = orden.getDetalles().get(0);
        orden.setEstado("EN_PRODUCCION");
        detalle.setEstado("EN_PRODUCCION");
        ordenRepo.saveAndFlush(orden);
        LoteProduccion lote = crearLote(detalle, 10, "CONTROL_CALIDAD");

        produccionService.registrarControlCalidad(lote.getIdLote(), 6, 4, 0, null,
                "Aprobación parcial", usuario.getNombreUsuario());
        // En produccion la renovacion corre por listener AFTER_COMMIT/outbox; en test @Transactional se reserva el pedido en la tx actual.
        reservaService.reservarPedido(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow());

        Pedido actualizado = pedidoRepo.findById(pedido.getIdPedido()).orElseThrow();
        assertThat(actualizado.getEstado()).isEqualTo("EN_PRODUCCION");
        assertThat(actualizado.getEstadoAtencion()).isEqualTo(ReservaService.ATENCION_PRODUCCION);
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(6);
        assertThat(reservaService.reservadoActivoDetalle(
                actualizado.getDetalles().get(0).getIdDetallePedido())).isEqualTo(6);
        DetalleOrdenProduccion actualizadoDetalle = detalleOpRepo
                .findById(detalle.getIdDetalleOp()).orElseThrow();
        assertThat(actualizadoDetalle.getCantidadProducida()).isEqualTo(6);
        assertThat(actualizadoDetalle.getCantidadPendiente()).isEqualTo(4);
        assertThat(ordenRepo.findById(orden.getIdOrdenProduccion()).orElseThrow().getEstado())
                .isEqualTo("EN_PRODUCCION");
    }

    @Test
    @DisplayName("10.15 La reserva se renueva al ingresar stock nuevo")
    void reservaSeRenuevaAlIngresarStock() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-015");
        Modelo modelo = crearModelo("RENOVAR");
        Talla talla = crearTalla("31", 15);
        Color color = crearColor("Naranja");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-015");
        InventarioProducto inventario = crearInventarioProducto(variante, 0);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-015", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");
        Pedido pedido = crearPedido(cliente, usuario, variante, 5);

        assertThat(reservaService.reservadoActivoDetalle(
                pedido.getDetalles().get(0).getIdDetallePedido())).isZero();

        inventario.setStockActual(5);
        inventarioProductoRepo.saveAndFlush(inventario);
        int reservados = reservaService.reservarPedido(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow());

        Pedido actualizado = pedidoRepo.findById(pedido.getIdPedido()).orElseThrow();
        assertThat(reservados).isEqualTo(5);
        assertThat(reservaService.reservadoActivoDetalle(
                actualizado.getDetalles().get(0).getIdDetallePedido())).isEqualTo(5);
        assertThat(actualizado.getEstadoAtencion()).isEqualTo(ReservaService.ATENCION_LISTO);
    }

    @Test
    @DisplayName("10.16 La receta calcula costo por par y por docena sin invertir la base")
    void recetaCalculaParYDocenaSinInvertir() {
        Modelo modelo = crearModelo("RECETA-BASE");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-RECETA", "10");
        FichaTecnica ficha = crearFicha(modelo, material, "2", "0", "0", "DOCENA");

        DetalleFichaTecnica detalle = ficha.getDetalles().get(0);
        assertThat(ficha.getCostoMaterialesPorPar()).isEqualByComparingTo("1.66666667");
        assertThat(ficha.getCostoMaterialesPorDocena()).isEqualByComparingTo("20.00");
        assertThat(detalle.getCostoPorPar()).isEqualByComparingTo("1.66666667");
        assertThat(detalle.getCostoPorDocena()).isEqualByComparingTo("20.00");

        FichaTecnicaService.ResultadoSimulacion simulacion = fichaService.simularProduccion(
                modelo.getIdModelo(), BigDecimal.ONE, "DOCENA");
        assertThat(simulacion.lineas()).hasSize(1);
        assertThat(simulacion.lineas().get(0).costoPorPar()).isEqualByComparingTo("1.66666667");
        assertThat(simulacion.lineas().get(0).costoPorDocena()).isEqualByComparingTo("20.00");
        assertThat(simulacion.costoMaterialesEstimado()).isEqualByComparingTo("20.00");
        assertThat(simulacion.paresObjetivo()).isEqualTo(12);
    }

    @Test
    @DisplayName("10.17 La producción de un pedido no se descuenta de la cola de otro pedido del mismo SKU")
    void produccionNoSeMezclaEntrePedidosDelMismoSku() {
        Usuario usuario = crearUsuario();
        Cliente clienteUno = crearCliente("PED-017A");
        Cliente clienteDos = crearCliente("PED-017B");
        Modelo modelo = crearModelo("COLA-AISLADA");
        Talla talla = crearTalla("30", 17);
        Color color = crearColor("Celeste");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-017");
        crearInventarioProducto(variante, 0);
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-PED-017", "10");
        crearInventarioMaterial(material, "100");
        crearFicha(modelo, material, "0.5", "2", "1");

        Pedido primero = crearPedido(clienteUno, usuario, variante, 5);
        Pedido segundo = crearPedido(clienteDos, usuario, variante, 5);
        produccionService.crearOrdenDesdePedido(primero.getIdPedido(), null, usuario.getNombreUsuario());

        ReservaService.PedidoAtencion atencionPrimero = atencionDe(primero);
        ReservaService.PedidoAtencion atencionSegundo = atencionDe(segundo);
        assertThat(atencionPrimero.totalEnProduccion()).isEqualTo(5);
        assertThat(atencionSegundo.totalEnProduccion()).isZero();
        assertThat(atencionSegundo.estadoAtencion()).isEqualTo(ReservaService.ATENCION_PENDIENTE);
    }

    @Test
    @DisplayName("10.18 Una venta independiente no puede consumir stock reservado para un pedido")
    void ventaIndependienteNoConsumeStockReservado() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-018");
        Modelo modelo = crearModelo("VENTA-RESERVADA");
        Talla talla = crearTalla("29", 18);
        Color color = crearColor("Plateado");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-018");
        crearInventarioProducto(variante, 10);
        crearPedido(cliente, usuario, variante, 8);

        assertThatThrownBy(() -> registrarVenta(usuario, cliente, null, variante, 3))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Disponible libre");
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(10);
        assertThat(ventaRepo.findAll()).isEmpty();
    }

    @Test
    @DisplayName("10.19 Una venta independiente con stock libre descuenta solo la disponibilidad real")
    void ventaIndependienteConStockLibreDescuentaDisponibilidad() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-019");
        Modelo modelo = crearModelo("VENTA-LIBRE");
        Talla talla = crearTalla("28", 19);
        Color color = crearColor("Blanco");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-019");
        crearInventarioProducto(variante, 10);
        Pedido pedido = crearPedido(cliente, usuario, variante, 8);

        registrarVenta(usuario, cliente, null, variante, 2);

        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(8);
        assertThat(ventaRepo.findAll()).hasSize(1);
        assertThat(reservaService.reservadoActivoDetalle(
                pedido.getDetalles().get(0).getIdDetallePedido())).isEqualTo(8);
    }

    @Test
    @DisplayName("10.20 La entrega sin reservas completas se bloquea")
    void entregaSinReservaCompletaSeBloquea() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-020");
        Modelo modelo = crearModelo("ENTREGA-BLOQUEADA");
        Talla talla = crearTalla("27", 20);
        Color color = crearColor("Gris");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-020");
        crearInventarioProducto(variante, 4);
        Pedido pedido = crearPedido(cliente, usuario, variante, 10);

        assertThatThrownBy(() -> pedidoService.entregarPedido(pedido.getIdPedido(), usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no está cubierto por reservas");
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(4);
        assertThat(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow().getEstado())
                .isNotEqualTo("ENTREGADO");
        assertThat(reservaService.reservadoActivoDetalle(
                pedido.getDetalles().get(0).getIdDetallePedido())).isEqualTo(4);
    }

    @Test
    @DisplayName("10.21 El ingreso de stock por catálogo renueva la reserva y permite entregar")
    void ingresoStockPorCatalogoRenuevaReserva() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-021");
        Modelo modelo = crearModelo("RENOVAR-CATALOGO");
        Talla talla = crearTalla("26", 21);
        Color color = crearColor("Amarillo");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-021");
        crearInventarioProducto(variante, 4);
        Pedido pedido = crearPedido(cliente, usuario, variante, 10);

        catalogoService.registrarMovimiento(variante.getIdVariante(), "ENTRADA_AJUSTE", 6,
                "Ingreso de producción", usuario.getNombreUsuario());
        // En produccion la renovacion corre por listener AFTER_COMMIT/outbox; en test @Transactional se reserva el pedido en la tx actual.
        reservaService.reservarPedido(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow());

        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(10);
        assertThat(reservaService.reservadoActivoDetalle(
                pedido.getDetalles().get(0).getIdDetallePedido())).isEqualTo(10);

        pedidoService.entregarPedido(pedido.getIdPedido(), usuario.getNombreUsuario());

        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isZero();
        assertThat(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow().getEstado())
                .isEqualTo("ENTREGADO");
        assertThat(reservaService.reservadoActivoDetalle(
                pedido.getDetalles().get(0).getIdDetallePedido())).isZero();
        assertThat(movimientoProductoRepo.findAll()).hasSize(2);
    }

    @Test
    @DisplayName("10.22 La venta vinculada parcial se rechaza aunque haya reserva")
    void ventaVinculadaParcialSeRechaza() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-022");
        Modelo modelo = crearModelo("VENTA-PARCIAL");
        Talla talla = crearTalla("25", 22);
        Color color = crearColor("Rosado");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-022");
        crearInventarioProducto(variante, 12);
        Pedido pedido = crearPedido(cliente, usuario, variante, 12);

        assertThatThrownBy(() -> registrarVenta(usuario, cliente, pedido, variante, 6))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exactamente");
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(12);
        assertThat(ventaRepo.findAll()).isEmpty();
    }

    @Test
    @DisplayName("10.23 La venta vinculada exacta consume la reserva y entrega el pedido")
    void ventaVinculadaExactaConsumeReserva() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-023");
        Modelo modelo = crearModelo("VENTA-EXACTA");
        Talla talla = crearTalla("24", 23);
        Color color = crearColor("Turquesa");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-023");
        crearInventarioProducto(variante, 12);
        Pedido pedido = crearPedido(cliente, usuario, variante, 12);

        registrarVenta(usuario, cliente, pedido, variante, 12);

        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isZero();
        assertThat(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow().getEstado())
                .isEqualTo("ENTREGADO");
        assertThat(reservaService.reservadoActivoDetalle(
                pedido.getDetalles().get(0).getIdDetallePedido())).isZero();
        assertThat(ventaRepo.findAll()).hasSize(1);
        assertThat(ventaRepo.findAll().get(0).getPedido().getIdPedido()).isEqualTo(pedido.getIdPedido());
    }

    @Test
    @DisplayName("10.24 La venta vinculada sin reserva completa se rechaza")
    void ventaVinculadaSinReservaCompletaSeRechaza() {
        Usuario usuario = crearUsuario();
        Cliente cliente = crearCliente("PED-024");
        Modelo modelo = crearModelo("VENTA-SIN-RESERVA");
        Talla talla = crearTalla("23", 24);
        Color color = crearColor("Coral");
        ProductoVariante variante = crearVariante(modelo, talla, color, "SKU-PED-024");
        crearInventarioProducto(variante, 4);
        Pedido pedido = crearPedido(cliente, usuario, variante, 10);

        assertThatThrownBy(() -> registrarVenta(usuario, cliente, pedido, variante, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no está completamente reservado");
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(4);
        assertThat(ventaRepo.findAll()).isEmpty();
    }

    @Test
    @DisplayName("10.25 La simulación escala correctamente 1, 2 y 3 docenas")
    void simulacionEscalaUnoDosTresDocenas() {
        Modelo modelo = crearModelo("RECETA-ESCALA");
        UnidadMedida unidad = crearUnidad("Unidad", "und");
        Material material = crearMaterial(unidad, "MAT-RECETA-ESCALA", "10");
        crearInventarioMaterial(material, "1000");
        crearFicha(modelo, material, "2", "0", "0", "DOCENA");

        FichaTecnicaService.ResultadoSimulacion una = fichaService.simularProduccion(
                modelo.getIdModelo(), BigDecimal.ONE, "DOCENA");
        FichaTecnicaService.ResultadoSimulacion dos = fichaService.simularProduccion(
                modelo.getIdModelo(), new BigDecimal("2"), "DOCENA");
        FichaTecnicaService.ResultadoSimulacion tres = fichaService.simularProduccion(
                modelo.getIdModelo(), new BigDecimal("3"), "DOCENA");

        assertThat(una.paresObjetivo()).isEqualTo(12);
        assertThat(dos.paresObjetivo()).isEqualTo(24);
        assertThat(tres.paresObjetivo()).isEqualTo(36);
        assertThat(una.costoMaterialesEstimado()).isEqualByComparingTo("20.00");
        assertThat(dos.costoMaterialesEstimado()).isEqualByComparingTo("40.00");
        assertThat(tres.costoMaterialesEstimado()).isEqualByComparingTo("60.00");
        assertThat(tres.lineas().get(0).costoPorDocena()).isEqualByComparingTo("20.00");
    }

    private void registrarVenta(Usuario usuario, Cliente cliente, Pedido pedido,
                                ProductoVariante variante, int cantidad) {
        ventaService.registrarVenta(
                cliente.getIdCliente(), pedido != null ? pedido.getIdPedido() : null,
                "CONTADO", null, "EFECTIVO", BigDecimal.ZERO, null, false,
                List.of(variante.getIdVariante()), List.of(cantidad),
                List.of(new BigDecimal("20")), List.of("PAR"), usuario.getNombreUsuario());
    }

    private Pedido crearPedido(Cliente cliente, Usuario usuario, ProductoVariante variante, int cantidad) {
        pedidoService.crearPedido(
                cliente.getIdCliente(), LocalDate.now().plusDays(5), null,
                List.of(variante.getIdVariante()), List.of(cantidad),
                List.of(new BigDecimal("20")), List.of("PAR"),
                usuario.getNombreUsuario());
        return pedidoRepo.findAllByOrderByFechaPedidoDesc().get(0);
    }

    private ReservaService.PedidoAtencion atencionDe(Pedido pedido) {
        return reservaService.listarPedidosPorAtender().stream()
                .filter(a -> a.idPedido().equals(pedido.getIdPedido()))
                .findFirst()
                .orElseThrow();
    }

    private OrdenProduccion ordenActiva(Pedido pedido) {
        return ordenRepo.findByPedidoIdPedidoAndEstadoNotInOrderByFechaCreacionDesc(
                        pedido.getIdPedido(), List.of("COMPLETADA", "CANCELADA"))
                .stream()
                .findFirst()
                .orElseThrow();
    }
}
