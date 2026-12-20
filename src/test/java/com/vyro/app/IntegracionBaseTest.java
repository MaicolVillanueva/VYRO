package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.service.*;
import com.vyro.app.util.CalculoPagoTrabajo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Base para pruebas de integración con H2 en modo PostgreSQL. Cada prueba se
 * ejecuta dentro de una transacción que se revierte al terminar.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
abstract class IntegracionBaseTest {

    @Autowired protected RolRepository rolRepo;
    @Autowired protected UsuarioRepository usuarioRepo;
    @Autowired protected AreaRepository areaRepo;
    @Autowired protected TrabajadorRepository trabajadorRepo;
    @Autowired protected ModalidadPagoRepository modalidadRepo;
    @Autowired protected TarifaTrabajadorRepository tarifaRepo;
    @Autowired protected RegistroTrabajoRepository registroRepo;
    @Autowired protected LiquidacionTrabajadorRepository liquidacionRepo;
    @Autowired protected PagoTrabajadorRepository pagoRepo;
    @Autowired protected MovimientoTrabajadorRepository movimientoTrabajoRepo;

    @Autowired protected UnidadMedidaRepository unidadRepo;
    @Autowired protected MaterialRepository materialRepo;
    @Autowired protected InventarioMaterialRepository inventarioMaterialRepo;
    @Autowired protected MovimientoMaterialRepository movimientoMaterialRepo;
    @Autowired protected EtapaProduccionRepository etapaRepo;
    @Autowired protected ModeloRepository modeloRepo;
    @Autowired protected TallaRepository tallaRepo;
    @Autowired protected ColorRepository colorRepo;
    @Autowired protected ProductoVarianteRepository varianteRepo;
    @Autowired protected InventarioProductoRepository inventarioProductoRepo;
    @Autowired protected ClienteRepository clienteRepo;
    @Autowired protected FichaTecnicaRepository fichaRepo;
    @Autowired protected PedidoRepository pedidoRepo;
    @Autowired protected OrdenProduccionRepository ordenRepo;
    @Autowired protected DetalleOrdenProduccionRepository detalleOpRepo;
    @Autowired protected RequerimientoMaterialOpRepository requerimientoRepo;
    @Autowired protected LoteProduccionRepository loteRepo;
    @Autowired protected LoteEtapaRepository loteEtapaRepo;
    @Autowired protected ConsumoMaterialLoteRepository consumoRepo;
    @Autowired protected ReservaStockProductoRepository reservaRepo;
    @Autowired protected VentaRepository ventaRepo;
    @Autowired protected MovimientoProductoRepository movimientoProductoRepo;

    @Autowired protected PagoTrabajadorService pagoService;
    @Autowired protected PedidoService pedidoService;
    @Autowired protected ReservaService reservaService;
    @Autowired protected ProduccionService produccionService;
    @Autowired protected FichaTecnicaService fichaService;
    @Autowired protected VentaService ventaService;
    @Autowired protected CatalogoService catalogoService;

    protected Usuario crearUsuario() {
        return crearUsuario("admin", "admin@vyro.local", "ADMIN");
    }

    protected Usuario crearUsuario(String nombreUsuario, String correo, String rolNombre) {
        Rol rol = rolRepo.findByNombre(rolNombre).orElseGet(() -> {
            Rol nuevo = new Rol();
            nuevo.setNombre(rolNombre);
            nuevo.setDescripcion("Rol de prueba");
            nuevo.setEstado(true);
            return rolRepo.save(nuevo);
        });

        Usuario usuario = new Usuario();
        usuario.setRol(rol);
        usuario.setNombres("Usuario");
        usuario.setApellidos("Prueba");
        usuario.setCorreo(correo);
        usuario.setNombreUsuario(nombreUsuario);
        usuario.setPasswordHash("no-usado");
        usuario.setEstado(true);
        return usuarioRepo.save(usuario);
    }

    protected Area crearArea(String nombre) {
        Area area = new Area();
        area.setNombre(nombre);
        area.setEstado(true);
        return areaRepo.save(area);
    }

    protected Trabajador crearTrabajador(Area area, String documento) {
        Trabajador trabajador = new Trabajador();
        trabajador.setArea(area);
        trabajador.setTipoDocumento("DNI");
        trabajador.setNumeroDocumento(documento);
        trabajador.setNombres("Trabajador");
        trabajador.setApellidos("Prueba");
        trabajador.setFechaIngreso(LocalDate.now());
        trabajador.setEstado(true);
        return trabajadorRepo.save(trabajador);
    }

    protected ModalidadPago crearModalidad(String nombre) {
        ModalidadPago modalidad = new ModalidadPago();
        modalidad.setNombre(nombre);
        modalidad.setTipoCalculo(nombre.toUpperCase().contains("DOCENA") ? "DOCENA" : "PAR");
        modalidad.setEstado(true);
        return modalidadRepo.save(modalidad);
    }

    protected EtapaProduccion crearEtapa(String nombre, int orden) {
        EtapaProduccion etapa = new EtapaProduccion();
        etapa.setNombre(nombre);
        etapa.setOrden(orden);
        etapa.setEstado(true);
        return etapaRepo.save(etapa);
    }

    protected List<EtapaProduccion> crearEtapasEstandar() {
        List<EtapaProduccion> etapas = new ArrayList<>();
        String[] nombres = {"CORTE", "APARADO", "ALISTADO", "PERFILADO", "EMPAQUE", "CONTROL_CALIDAD", "TERMINADO"};
        for (int i = 0; i < nombres.length; i++) {
            etapas.add(crearEtapa(nombres[i], i + 1));
        }
        return etapas;
    }

    protected Modelo crearModelo(String sufijo) {
        Modelo modelo = new Modelo();
        modelo.setCodigo("MOD-" + sufijo);
        modelo.setNombre("Modelo " + sufijo);
        modelo.setPrecioBase(new BigDecimal("20"));
        modelo.setPrecioDocena(new BigDecimal("240"));
        modelo.setBasePrecioVenta("PAR");
        modelo.setEstado(true);
        return modeloRepo.save(modelo);
    }

    protected Talla crearTalla(String nombre, int orden) {
        Talla talla = new Talla();
        talla.setNombre(nombre);
        talla.setOrden(orden);
        talla.setEstado(true);
        return tallaRepo.save(talla);
    }

    protected Color crearColor(String nombre) {
        Color color = new Color();
        color.setNombre(nombre);
        color.setCodigoHex("#000000");
        color.setEstado(true);
        return colorRepo.save(color);
    }

    protected ProductoVariante crearVariante(Modelo modelo, Talla talla, Color color, String sku) {
        ProductoVariante variante = new ProductoVariante();
        variante.setModelo(modelo);
        variante.setTalla(talla);
        variante.setColor(color);
        variante.setCodigoSku(sku);
        variante.setEstado(true);
        return varianteRepo.save(variante);
    }

    protected InventarioProducto crearInventarioProducto(ProductoVariante variante, int stock) {
        InventarioProducto inventario = new InventarioProducto();
        inventario.setVariante(variante);
        inventario.setStockActual(stock);
        inventario.setStockMinimo(0);
        inventario.setFechaActualizacion(LocalDateTime.now());
        return inventarioProductoRepo.save(inventario);
    }

    protected Cliente crearCliente(String documento) {
        Cliente cliente = new Cliente();
        cliente.setTipoDocumento("DNI");
        cliente.setNumeroDocumento(documento);
        cliente.setNombreRazonSocial("Cliente " + documento);
        cliente.setLimiteCredito(new BigDecimal("1000"));
        cliente.setDiasCredito(7);
        cliente.setEstado(true);
        return clienteRepo.save(cliente);
    }

    protected UnidadMedida crearUnidad(String nombre, String abreviatura) {
        UnidadMedida unidad = new UnidadMedida();
        unidad.setNombre(nombre);
        unidad.setAbreviatura(abreviatura);
        unidad.setEstado(true);
        return unidadRepo.save(unidad);
    }

    protected Material crearMaterial(UnidadMedida unidad, String codigo, String costo) {
        Material material = new Material();
        material.setUnidad(unidad);
        material.setCodigo(codigo);
        material.setNombre("Material " + codigo);
        material.setCostoPromedio(new BigDecimal(costo));
        material.setEstado(true);
        return materialRepo.save(material);
    }

    protected InventarioMaterial crearInventarioMaterial(Material material, String stock) {
        InventarioMaterial inventario = new InventarioMaterial();
        inventario.setMaterial(material);
        inventario.setStockActual(new BigDecimal(stock));
        inventario.setStockMinimo(BigDecimal.ZERO);
        return inventarioMaterialRepo.save(inventario);
    }

    protected FichaTecnica crearFicha(Modelo modelo, Material material, String consumoPorPar,
                                      String manoObra, String otrosGastos) {
        return crearFicha(modelo, material, consumoPorPar, manoObra, otrosGastos, CalculadoraBase.PAR);
    }

    protected FichaTecnica crearFicha(Modelo modelo, Material material, String cantidadOriginal,
                                      String manoObra, String otrosGastos, String baseConsumo) {
        fichaService.guardarNuevaVersion(
                modelo.getIdModelo(), "Ficha de prueba", new BigDecimal(manoObra),
                new BigDecimal(otrosGastos), List.of(material.getIdMaterial()),
                List.of(new BigDecimal(cantidadOriginal)), List.of(baseConsumo));
        return fichaRepo.findFirstByModeloIdModeloAndEstadoTrueOrderByVersionDesc(modelo.getIdModelo())
                .orElseThrow();
    }

    protected TarifaTrabajador crearTarifa(Trabajador trabajador, Modelo modelo, ModalidadPago modalidad,
                                            EtapaProduccion etapa, String monto, String base,
                                            String tipo, String regla, String frecuencia,
                                            LocalDate fechaInicio) {
        TarifaTrabajador tarifa = new TarifaTrabajador();
        tarifa.setTrabajador(trabajador);
        tarifa.setModelo(modelo);
        tarifa.setModalidad(modalidad);
        tarifa.setEtapa(etapa);
        tarifa.setMonto(new BigDecimal(monto));
        tarifa.setBaseCalculo(base);
        tarifa.setTipoCantidadPago(tipo);
        tarifa.setReglaFraccion(regla);
        tarifa.setFrecuenciaPago(frecuencia);
        tarifa.setFechaInicio(fechaInicio != null ? fechaInicio : LocalDate.now());
        tarifa.setEstado(true);
        return tarifaRepo.save(tarifa);
    }

    protected OrdenProduccion crearOrden(Usuario usuario, Pedido pedido, Modelo modelo,
                                         ProductoVariante variante, FichaTecnica ficha, int cantidad) {
        OrdenProduccion orden = new OrdenProduccion();
        orden.setCodigo("OP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        orden.setPedido(pedido);
        orden.setUsuario(usuario);
        orden.setEstado("PENDIENTE");
        orden.setObservacion("Orden de prueba");

        DetalleOrdenProduccion detalle = new DetalleOrdenProduccion();
        detalle.setOrdenProduccion(orden);
        detalle.setVariante(variante);
        detalle.setFicha(ficha);
        detalle.setCantidadSolicitada(cantidad);
        detalle.setCantidadProducida(0);
        detalle.setCantidadPendiente(cantidad);
        detalle.setEstado("PENDIENTE");
        orden.getDetalles().add(detalle);

        return ordenRepo.save(orden);
    }

    protected DetalleOrdenProduccion primerDetalle(OrdenProduccion orden) {
        return orden.getDetalles().get(0);
    }

    protected LoteProduccion crearLote(DetalleOrdenProduccion detalle, int cantidad, String estado) {
        LoteProduccion lote = new LoteProduccion();
        lote.setDetalleOp(detalle);
        lote.setCodigo("LOTE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        lote.setCantidadProgramada(cantidad);
        lote.setCantidadIniciada(cantidad);
        lote.setEstado(estado);
        lote.setCostoManoObraPorPar(detalle.getFicha() != null
                ? detalle.getFicha().getCostoManoObraPorPar() : BigDecimal.ZERO);
        return loteRepo.save(lote);
    }

    protected RegistroTrabajo registrarTrabajo(Modelo modelo, EtapaProduccion etapa, TarifaTrabajador tarifa,
                                               Trabajador trabajador, int pares, LocalDate fecha) {
        return pagoService.registrarTrabajoPorModelo(trabajador.getIdTrabajador(), modelo.getIdModelo(),
                etapa != null ? etapa.getIdEtapa() : null, pares, pares, pares, 0, 0, fecha, null);
    }

    /**
     * Constantes locales para no acoplar las pruebas a un enum inexistente.
     */
    protected static final class CalculadoraBase {
        public static final String PAR = "PAR";
        public static final String DOCENA = "DOCENA";
        private CalculadoraBase() {
        }
    }

    protected String basePar() {
        return CalculoPagoTrabajo.BASE_PAR;
    }

    protected String baseDocena() {
        return CalculoPagoTrabajo.BASE_DOCENA;
    }
}
