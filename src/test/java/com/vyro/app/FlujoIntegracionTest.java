package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.service.CompraService;
import com.vyro.app.service.FichaTecnicaService;
import com.vyro.app.service.PedidoService;
import com.vyro.app.service.ProduccionService;
import com.vyro.app.service.VentaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class FlujoIntegracionTest {

    @Autowired private RolRepository rolRepo;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private UnidadMedidaRepository unidadRepo;
    @Autowired private MaterialRepository materialRepo;
    @Autowired private InventarioMaterialRepository inventarioMaterialRepo;
    @Autowired private MovimientoMaterialRepository movimientoMaterialRepo;
    @Autowired private EtapaProduccionRepository etapaRepo;
    @Autowired private ModeloRepository modeloRepo;
    @Autowired private TallaRepository tallaRepo;
    @Autowired private ColorRepository colorRepo;
    @Autowired private ProductoVarianteRepository varianteRepo;
    @Autowired private InventarioProductoRepository inventarioProductoRepo;
    @Autowired private ClienteRepository clienteRepo;
    @Autowired private FichaTecnicaRepository fichaRepo;
    @Autowired private PedidoRepository pedidoRepo;
    @Autowired private VentaRepository ventaRepo;
    @Autowired private OrdenProduccionRepository ordenRepo;
    @Autowired private DetalleOrdenProduccionRepository detalleOpRepo;
    @Autowired private LoteProduccionRepository loteRepo;
    @Autowired private ConsumoMaterialLoteRepository consumoRepo;
    @Autowired private OrdenCompraRepository ordenCompraRepo;
    @Autowired private DetalleOrdenCompraRepository detalleCompraRepo;
    @Autowired private ProveedorRepository proveedorRepo;

    @Autowired private FichaTecnicaService fichaService;
    @Autowired private PedidoService pedidoService;
    @Autowired private ProduccionService produccionService;
    @Autowired private VentaService ventaService;
    @Autowired private CompraService compraService;

    @Test
    @DisplayName("16. Pedido y venta conservan el precio original por docena y normalizan por par")
    void pedidoYVentaConservanPrecioOriginalPorDocena() {
        Usuario usuario = crearUsuario();
        Modelo modelo = crearModelo();
        Talla talla = crearTalla();
        Color color = crearColor();
        ProductoVariante variante = crearVariante(modelo, talla, color);
        Cliente cliente = crearCliente();

        crearInventarioProducto(variante);
        InventarioProducto inventario = inventarioProductoRepo
                .findByVarianteIdVariante(variante.getIdVariante()).orElseThrow();
        inventario.setStockActual(24);
        inventarioProductoRepo.save(inventario);

        pedidoService.crearPedido(
                cliente.getIdCliente(), LocalDate.now().plusDays(3), "Pedido por docena",
                List.of(variante.getIdVariante()),
                List.of(12),
                List.of(new BigDecimal("120")),
                List.of("DOCENA"),
                usuario.getNombreUsuario());

        Pedido pedido = pedidoRepo.findAll().stream().findFirst().orElseThrow();
        DetallePedido detallePedido = pedido.getDetalles().get(0);
        assertThat(detallePedido.getPrecioOriginal()).isEqualByComparingTo("120.00000000");
        assertThat(detallePedido.getBasePrecio()).isEqualTo("DOCENA");
        assertThat(detallePedido.getPrecioUnitario()).isEqualByComparingTo("10.00000000");
        assertThat(detallePedido.getSubtotal()).isEqualByComparingTo("120.00");
        assertThat(pedido.getTotal()).isEqualByComparingTo("120.00");

        ventaService.registrarVenta(
                cliente.getIdCliente(), null, "CONTADO", null, "EFECTIVO",
                BigDecimal.ZERO, null, false,
                List.of(variante.getIdVariante()),
                List.of(12),
                List.of(new BigDecimal("120")),
                List.of("DOCENA"),
                usuario.getNombreUsuario());

        Venta venta = ventaRepo.findAll().stream().findFirst().orElseThrow();
        DetalleVenta detalleVenta = venta.getDetalles().get(0);
        assertThat(detalleVenta.getPrecioOriginal()).isEqualByComparingTo("120.00000000");
        assertThat(detalleVenta.getBasePrecio()).isEqualTo("DOCENA");
        assertThat(detalleVenta.getPrecioUnitario()).isEqualByComparingTo("10.00000000");
        assertThat(detalleVenta.getSubtotal()).isEqualByComparingTo("120.00");
        assertThat(venta.getTotal()).isEqualByComparingTo("120.00");
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(12);
    }

    @Test
    @DisplayName("15. Pedido -> produccion -> compras -> inventario -> ventas conserva stock y costos")
    void flujoCompletoPedidoProduccionCompraInventarioVenta() {
        Usuario usuario = crearUsuario();
        UnidadMedida unidad = crearUnidad();
        Material material = crearMaterial(unidad);
        InventarioMaterial inventarioMaterial = crearInventarioMaterial(material, "100");
        crearEtapas();

        Modelo modelo = crearModelo();
        Talla talla = crearTalla();
        Color color = crearColor();
        ProductoVariante variante = crearVariante(modelo, talla, color);
        crearInventarioProducto(variante);
        Cliente cliente = crearCliente();
        Proveedor proveedor = crearProveedor();

        fichaService.guardarNuevaVersion(
                modelo.getIdModelo(),
                "Ficha de integracion",
                new BigDecimal("5"),
                new BigDecimal("1"),
                List.of(material.getIdMaterial()),
                List.of(new BigDecimal("0.5")),
                List.of("PAR"));

        FichaTecnica ficha = fichaRepo
                .findFirstByModeloIdModeloAndEstadoTrueOrderByVersionDesc(modelo.getIdModelo())
                .orElseThrow();
        assertThat(ficha.getCostoMaterialesPorPar()).isEqualByComparingTo("5.00000000");
        assertThat(ficha.getCostoFabricacionPorPar()).isEqualByComparingTo("11.00000000");

        pedidoService.crearPedido(
                cliente.getIdCliente(), LocalDate.now().plusDays(5), "Pedido de integracion",
                List.of(variante.getIdVariante()),
                List.of(12),
                List.of(new BigDecimal("20")),
                usuario.getNombreUsuario());

        Pedido pedido = pedidoRepo.findAll().stream().findFirst().orElseThrow();
        assertThat(pedido.getTotal()).isEqualByComparingTo("240.00");
        assertThat(pedido.getTotalPares()).isEqualTo(12);

        produccionService.crearOrdenDesdePedido(pedido.getIdPedido(), "Orden desde pedido", usuario.getNombreUsuario());
        assertThat(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow().getEstado())
                .isEqualTo("EN_PRODUCCION");

        OrdenProduccion orden = ordenRepo.findAll().stream().findFirst().orElseThrow();
        DetalleOrdenProduccion detalle = detalleOpRepo.findAll().stream().findFirst().orElseThrow();
        assertThat(detalle.getCantidadSolicitada()).isEqualTo(12);

        produccionService.crearLoteParcial(
                detalle.getIdDetalleOp(), 12, "Lote de integracion", usuario.getNombreUsuario());

        LoteProduccion lote = loteRepo.findAll().stream().findFirst().orElseThrow();
        ConsumoMaterialLote consumo = consumoRepo.findByLoteIdLoteOrderByIdConsumoAsc(lote.getIdLote())
                .stream().findFirst().orElseThrow();

        assertThat(inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial())
                .orElseThrow().getStockActual()).isEqualByComparingTo("94.00000000");
        assertThat(consumo.getCantidadPlanificada()).isEqualByComparingTo("6.00000000");
        assertThat(consumo.getCantidadEntregada()).isEqualByComparingTo("6.00000000");
        assertThat(consumo.getCostoUnitario()).isEqualByComparingTo("10.00000000");

        produccionService.confirmarConsumoReal(
                lote.getIdLote(),
                List.of(consumo.getIdConsumo()),
                List.of(new BigDecimal("5")),
                List.of(new BigDecimal("0.5")),
                "Consumo real con merma",
                usuario.getNombreUsuario());

        ConsumoMaterialLote consumoConfirmado = consumoRepo.findById(consumo.getIdConsumo()).orElseThrow();
        assertThat(consumoConfirmado.getCantidadDevuelta()).isEqualByComparingTo("0.50000000");
        assertThat(consumoConfirmado.getMerma()).isEqualByComparingTo("0.50000000");
        assertThat(consumoConfirmado.getCostoTotal()).isEqualByComparingTo("55.00");
        assertThat(inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial())
                .orElseThrow().getStockActual()).isEqualByComparingTo("94.50000000");

        assertThatThrownBy(() -> produccionService.confirmarConsumoReal(
                lote.getIdLote(),
                List.of(consumo.getIdConsumo()),
                List.of(new BigDecimal("5")),
                List.of(new BigDecimal("0.5")),
                null,
                usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ya fue confirmado");
        assertThat(inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial())
                .orElseThrow().getStockActual()).isEqualByComparingTo("94.50000000");

        for (int i = 0; i < 5; i++) {
            produccionService.avanzarEtapa(lote.getIdLote(), null, usuario.getNombreUsuario());
        }
        LoteProduccion loteEnCalidad = loteRepo.findById(lote.getIdLote()).orElseThrow();
        assertThat(loteEnCalidad.getEstado()).isEqualTo("CONTROL_CALIDAD");

        produccionService.registrarControlCalidad(
                lote.getIdLote(), 12, 0, 0, null,
                "Lote aprobado", usuario.getNombreUsuario());

        LoteProduccion loteTerminado = loteRepo.findById(lote.getIdLote()).orElseThrow();
        assertThat(loteTerminado.getEstado()).isEqualTo("TERMINADO");
        assertThat(loteTerminado.getCantidadTerminada()).isEqualTo(12);
        assertThat(loteTerminado.getCostoMaterialesReal()).isEqualByComparingTo("55.00");
        assertThat(loteTerminado.getCostoManoObraReal()).isEqualByComparingTo("60.00");
        assertThat(loteTerminado.getOtrosGastosReal()).isEqualByComparingTo("12.00");
        assertThat(loteTerminado.getCostoTotalReal()).isEqualByComparingTo("127.00");
        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isEqualTo(12);
        assertThat(ordenRepo.findById(orden.getIdOrdenProduccion()).orElseThrow().getEstado())
                .isEqualTo("COMPLETADA");
        assertThat(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow().getEstado())
                .isEqualTo("LISTO");

        ventaService.registrarVenta(
                cliente.getIdCliente(), pedido.getIdPedido(), "CONTADO", null, "EFECTIVO",
                BigDecimal.ZERO, null, false,
                List.of(variante.getIdVariante()),
                List.of(12),
                List.of(new BigDecimal("20")),
                usuario.getNombreUsuario());

        assertThat(inventarioProductoRepo.findByVarianteIdVariante(variante.getIdVariante())
                .orElseThrow().getStockActual()).isZero();
        assertThat(pedidoRepo.findById(pedido.getIdPedido()).orElseThrow().getEstado())
                .isEqualTo("ENTREGADO");

        compraService.crearOrdenCompra(
                proveedor.getIdProveedor(), LocalDate.now().plusDays(3), "Compra de integracion",
                List.of(material.getIdMaterial()),
                List.of(new BigDecimal("100")),
                List.of(new BigDecimal("15")),
                usuario.getNombreUsuario());

        OrdenCompra ordenCompra = ordenCompraRepo.findAll().stream().findFirst().orElseThrow();
        DetalleOrdenCompra detalleCompra = detalleCompraRepo.findAll().stream().findFirst().orElseThrow();
        compraService.registrarRecepcion(
                ordenCompra.getIdOrdenCompra(), "F001", "Recepcion completa",
                List.of(detalleCompra.getIdDetalleCompra()),
                List.of("100"),
                usuario.getNombreUsuario());

        InventarioMaterial inventarioFinal = inventarioMaterialRepo
                .findByMaterialIdMaterial(material.getIdMaterial()).orElseThrow();
        Material materialFinal = materialRepo.findById(material.getIdMaterial()).orElseThrow();

        assertThat(inventarioFinal.getStockActual()).isEqualByComparingTo("194.50000000");
        assertThat(materialFinal.getCostoPromedio())
                .isEqualByComparingTo("12.57069409");
        assertThat(ordenCompraRepo.findById(ordenCompra.getIdOrdenCompra()).orElseThrow().getEstado())
                .isEqualTo("RECIBIDA");

        MovimientoMaterial entradaCompra = movimientoMaterialRepo.findAll().stream()
                .filter(m -> "ENTRADA_COMPRA".equals(m.getTipoMovimiento()))
                .findFirst()
                .orElseThrow();
        assertThat(entradaCompra.getCantidad()).isEqualByComparingTo("100.00000000");
        assertThat(entradaCompra.getStockAnterior()).isEqualByComparingTo("94.50000000");
        assertThat(entradaCompra.getStockNuevo()).isEqualByComparingTo("194.50000000");
        assertThat(entradaCompra.getCostoUnitario()).isEqualByComparingTo("15.00000000");
        assertThat(entradaCompra.getCostoTotal()).isEqualByComparingTo("1500.00");

        MovimientoMaterial salidaLote = movimientoMaterialRepo.findAll().stream()
                .filter(m -> "SALIDA_PRODUCCION".equals(m.getTipoMovimiento()))
                .findFirst()
                .orElseThrow();
        assertThat(salidaLote.getCostoUnitario()).isEqualByComparingTo("10.00000000");
        assertThat(salidaLote.getCostoTotal()).isEqualByComparingTo("60.00");
        assertThat(inventarioMaterial).isNotNull();
    }

    private Usuario crearUsuario() {
        Rol rol = new Rol();
        rol.setNombre("ADMIN");
        rol.setDescripcion("Administrador");
        rol.setEstado(true);
        rol = rolRepo.save(rol);

        Usuario usuario = new Usuario();
        usuario.setRol(rol);
        usuario.setNombres("Admin");
        usuario.setApellidos("Prueba");
        usuario.setCorreo("admin-test@vyro.local");
        usuario.setNombreUsuario("admin");
        usuario.setPasswordHash("no-usado");
        usuario.setEstado(true);
        return usuarioRepo.save(usuario);
    }

    private UnidadMedida crearUnidad() {
        UnidadMedida unidad = new UnidadMedida();
        unidad.setNombre("Unidad");
        unidad.setAbreviatura("und");
        unidad.setEstado(true);
        return unidadRepo.save(unidad);
    }

    private Material crearMaterial(UnidadMedida unidad) {
        Material material = new Material();
        material.setUnidad(unidad);
        material.setCodigo("MAT-001");
        material.setNombre("Cuero de prueba");
        material.setCostoPromedio(new BigDecimal("10"));
        material.setEstado(true);
        return materialRepo.save(material);
    }

    private InventarioMaterial crearInventarioMaterial(Material material, String stock) {
        InventarioMaterial inventario = new InventarioMaterial();
        inventario.setMaterial(material);
        inventario.setStockActual(new BigDecimal(stock));
        inventario.setStockMinimo(BigDecimal.ZERO);
        return inventarioMaterialRepo.save(inventario);
    }

    private void crearEtapas() {
        String[] nombres = {"CORTE", "APARADO", "ALISTADO", "PERFILADO", "EMPAQUE", "CONTROL_CALIDAD", "TERMINADO"};
        for (int i = 0; i < nombres.length; i++) {
            EtapaProduccion etapa = new EtapaProduccion();
            etapa.setNombre(nombres[i]);
            etapa.setOrden(i + 1);
            etapa.setEstado(true);
            etapaRepo.save(etapa);
        }
    }

    private Modelo crearModelo() {
        Modelo modelo = new Modelo();
        modelo.setCodigo("MOD-001");
        modelo.setNombre("Modelo de prueba");
        modelo.setPrecioBase(new BigDecimal("20"));
        modelo.setPrecioDocena(new BigDecimal("240"));
        modelo.setBasePrecioVenta("PAR");
        modelo.setEstado(true);
        return modeloRepo.save(modelo);
    }

    private Talla crearTalla() {
        Talla talla = new Talla();
        talla.setNombre("40");
        talla.setOrden(1);
        talla.setEstado(true);
        return tallaRepo.save(talla);
    }

    private Color crearColor() {
        Color color = new Color();
        color.setNombre("Negro");
        color.setCodigoHex("#000000");
        color.setEstado(true);
        return colorRepo.save(color);
    }

    private ProductoVariante crearVariante(Modelo modelo, Talla talla, Color color) {
        ProductoVariante variante = new ProductoVariante();
        variante.setModelo(modelo);
        variante.setTalla(talla);
        variante.setColor(color);
        variante.setCodigoSku("SKU-001");
        variante.setEstado(true);
        return varianteRepo.save(variante);
    }

    private void crearInventarioProducto(ProductoVariante variante) {
        InventarioProducto inventario = new InventarioProducto();
        inventario.setVariante(variante);
        inventario.setStockActual(0);
        inventario.setStockMinimo(0);
        inventarioProductoRepo.save(inventario);
    }

    private Cliente crearCliente() {
        Cliente cliente = new Cliente();
        cliente.setTipoDocumento("DNI");
        cliente.setNumeroDocumento("12345678");
        cliente.setNombreRazonSocial("Cliente de prueba");
        cliente.setLimiteCredito(new BigDecimal("1000"));
        cliente.setDiasCredito(7);
        cliente.setEstado(true);
        return clienteRepo.save(cliente);
    }

    private Proveedor crearProveedor() {
        Proveedor proveedor = new Proveedor();
        proveedor.setRuc("20123456789");
        proveedor.setRazonSocial("Proveedor de prueba");
        proveedor.setEstado(true);
        return proveedorRepo.save(proveedor);
    }
}
