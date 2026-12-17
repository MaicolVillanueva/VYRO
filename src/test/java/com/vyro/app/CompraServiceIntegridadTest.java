package com.vyro.app;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import com.vyro.app.service.CompraService;
import com.vyro.app.service.MaterialService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class CompraServiceIntegridadTest {

    @Autowired private CompraService compraService;
    @Autowired private MaterialService materialService;
    @Autowired private ProveedorRepository proveedorRepo;
    @Autowired private MaterialRepository materialRepo;
    @Autowired private InventarioMaterialRepository inventarioMaterialRepo;
    @Autowired private MovimientoMaterialRepository movimientoMaterialRepo;
    @Autowired private OrdenCompraRepository ordenCompraRepo;
    @Autowired private DetalleOrdenCompraRepository detalleOrdenCompraRepo;
    @Autowired private RecepcionCompraRepository recepcionCompraRepo;
    @Autowired private UnidadMedidaRepository unidadRepo;
    @Autowired private UsuarioRepository usuarioRepo;
    @Autowired private RolRepository rolRepo;
    @Autowired private PlatformTransactionManager txManager;

    @AfterEach
    void limpiar() {
        TransactionTemplate tt = new TransactionTemplate(txManager);
        tt.executeWithoutResult(s -> {
            recepcionCompraRepo.deleteAll();
            detalleOrdenCompraRepo.deleteAll();
            ordenCompraRepo.deleteAll();
            movimientoMaterialRepo.deleteAll();
            inventarioMaterialRepo.deleteAll();
            materialRepo.deleteAll();
            unidadRepo.deleteAll();
            usuarioRepo.deleteAll();
            rolRepo.deleteAll();
            proveedorRepo.deleteAll();
        });
    }

    private <T> T tx(java.util.function.Supplier<T> work) {
        return new TransactionTemplate(txManager).execute(status -> work.get());
    }
    private void txRun(Runnable work) {
        new TransactionTemplate(txManager).executeWithoutResult(status -> work.run());
    }

    private Proveedor crearProveedor(String sufijo) {
        return tx(() -> {
            Proveedor p = new Proveedor();
            p.setRazonSocial("Proveedor " + sufijo);
            p.setRuc("20" + String.format("%09d", Math.abs(sufijo.hashCode()) % 1000000000));
            p.setEstado(true);
            return proveedorRepo.save(p);
        });
    }

    private Usuario crearUsuario(String nombre) {
        return tx(() -> {
            Rol rol = rolRepo.findByNombre("ADMIN").orElseGet(() -> {
                Rol r = new Rol();
                r.setNombre("ADMIN");
                r.setDescripcion("Admin");
                r.setEstado(true);
                return rolRepo.save(r);
            });
            Usuario u = new Usuario();
            u.setNombres("Usuario");
            u.setApellidos("Prueba");
            u.setNombreUsuario(nombre);
            u.setCorreo(nombre + "@vyro.local");
            u.setPasswordHash("x");
            u.setRol(rol);
            u.setEstado(true);
            return usuarioRepo.save(u);
        });
    }

    private UnidadMedida crearUnidad(String nombre, String abrev) {
        return tx(() -> {
            UnidadMedida u = new UnidadMedida();
            u.setNombre(nombre);
            u.setAbreviatura(abrev);
            u.setEstado(true);
            return unidadRepo.save(u);
        });
    }

    private Material crearMaterial(UnidadMedida unidad, String codigo, String costo) {
        return tx(() -> {
            Material m = new Material();
            m.setUnidad(unidad);
            m.setCodigo(codigo);
            m.setNombre("Material " + codigo);
            m.setCostoPromedio(new BigDecimal(costo));
            m.setEstado(true);
            return materialRepo.save(m);
        });
    }

    private void crearInventarioMaterial(Material material, String stock) {
        txRun(() -> {
            InventarioMaterial inv = new InventarioMaterial();
            inv.setMaterial(material);
            inv.setStockActual(new BigDecimal(stock));
            inventarioMaterialRepo.save(inv);
        });
    }

    private OrdenCompra crearOrden(Proveedor proveedor, Material material, String cant, String precio, String usuario) {
        compraService.crearOrdenCompra(proveedor.getIdProveedor(), LocalDate.now().plusDays(3), "OC",
                List.of(material.getIdMaterial()), List.of(new BigDecimal(cant)),
                List.of(new BigDecimal(precio)), usuario);
        return tx(() -> ordenCompraRepo.findAll().stream().reduce((a, b) -> b).orElseThrow());
    }

    private OrdenCompra crearOrdenDosMateriales(Proveedor proveedor, Material m1, Material m2, String usuario) {
        compraService.crearOrdenCompra(proveedor.getIdProveedor(), LocalDate.now().plusDays(2), "OC",
                List.of(m1.getIdMaterial(), m2.getIdMaterial()),
                List.of(new BigDecimal("5"), new BigDecimal("5")),
                List.of(new BigDecimal("8.00"), new BigDecimal("4.00")), usuario);
        return tx(() -> ordenCompraRepo.findAll().stream().reduce((a, b) -> b).orElseThrow());
    }

    private Integer detalleIdDeOrden(Integer idOrden, Integer idMaterial) {
        return tx(() -> detalleOrdenCompraRepo.findAll().stream()
                .filter(d -> d.getOrdenCompra().getIdOrdenCompra().equals(idOrden)
                        && d.getMaterial().getIdMaterial().equals(idMaterial))
                .findFirst().orElseThrow().getIdDetalleCompra());
    }

    private Integer primerDetalleId(Integer idOrden) {
        return tx(() -> detalleOrdenCompraRepo.findAll().stream()
                .filter(d -> d.getOrdenCompra().getIdOrdenCompra().equals(idOrden))
                .findFirst().orElseThrow().getIdDetalleCompra());
    }

    @Test
    @DisplayName("Recepcion calcula costo promedio ponderado con stock bloqueado y mantiene coherencia")
    void recepcionCalculaCostoPromedioPonderado() {
        Usuario usuario = crearUsuario("comp1");
        UnidadMedida und = crearUnidad("Kilo", "kg");
        Material material = crearMaterial(und, "MAT-COMP-1", "10.00000000");
        crearInventarioMaterial(material, "100");
        Proveedor proveedor = crearProveedor("COMP1");

        OrdenCompra oc = crearOrden(proveedor, material, "50", "20.00", usuario.getNombreUsuario());
        Integer detalleId = primerDetalleId(oc.getIdOrdenCompra());

        compraService.registrarRecepcion(oc.getIdOrdenCompra(), "FAC-1", "primera",
                List.of(detalleId), List.of("50"), usuario.getNombreUsuario());

        Material actualizado = tx(() -> materialRepo.findById(material.getIdMaterial()).orElseThrow());
        InventarioMaterial inv = tx(() -> inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial()).orElseThrow());
        assertThat(actualizado.getCostoPromedio()).isEqualByComparingTo("13.33333333");
        assertThat(inv.getStockActual()).isEqualByComparingTo("150.00000000");

        OrdenCompra oc2 = crearOrden(proveedor, material, "50", "16.00", usuario.getNombreUsuario());
        Integer det2 = primerDetalleId(oc2.getIdOrdenCompra());
        compraService.registrarRecepcion(oc2.getIdOrdenCompra(), "FAC-2", "segunda",
                List.of(det2), List.of("50"), usuario.getNombreUsuario());

        Material actualizado2 = tx(() -> materialRepo.findById(material.getIdMaterial()).orElseThrow());
        InventarioMaterial inv2 = tx(() -> inventarioMaterialRepo.findByMaterialIdMaterial(material.getIdMaterial()).orElseThrow());
        assertThat(actualizado2.getCostoPromedio()).isEqualByComparingTo("14.00000000");
        assertThat(inv2.getStockActual()).isEqualByComparingTo("200.00000000");
    }

    @Test
    @DisplayName("Recepcion rechaza cantidad mayor a pendiente y no deja movimientos parciales")
    void recepcionRechazaSobreRecepcionYRevierte() {
        Usuario usuario = crearUsuario("comp2");
        UnidadMedida und = crearUnidad("Unidad", "und");
        Material m1 = crearMaterial(und, "MAT-COMP-2A", "5.00000000");
        Material m2 = crearMaterial(und, "MAT-COMP-2B", "3.00000000");
        crearInventarioMaterial(m1, "10");
        crearInventarioMaterial(m2, "10");
        Proveedor proveedor = crearProveedor("COMP2");
        OrdenCompra oc = crearOrdenDosMateriales(proveedor, m1, m2, usuario.getNombreUsuario());
        Integer d1 = detalleIdDeOrden(oc.getIdOrdenCompra(), m1.getIdMaterial());
        Integer d2 = detalleIdDeOrden(oc.getIdOrdenCompra(), m2.getIdMaterial());

        long movimientosAntes = tx(() -> movimientoMaterialRepo.count());
        BigDecimal stock1Antes = tx(() -> inventarioMaterialRepo.findByMaterialIdMaterial(m1.getIdMaterial()).orElseThrow().getStockActual());
        BigDecimal stock2Antes = tx(() -> inventarioMaterialRepo.findByMaterialIdMaterial(m2.getIdMaterial()).orElseThrow().getStockActual());

        assertThatThrownBy(() -> compraService.registrarRecepcion(oc.getIdOrdenCompra(), "FAC-X", "err",
                List.of(d1, d2), List.of("2", "99"), usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("solo faltan");

        assertThat(tx(() -> inventarioMaterialRepo.findByMaterialIdMaterial(m1.getIdMaterial()).orElseThrow().getStockActual()))
                .isEqualByComparingTo(stock1Antes);
        assertThat(tx(() -> inventarioMaterialRepo.findByMaterialIdMaterial(m2.getIdMaterial()).orElseThrow().getStockActual()))
                .isEqualByComparingTo(stock2Antes);
        assertThat(tx(() -> movimientoMaterialRepo.count())).isEqualTo(movimientosAntes);
        OrdenCompra ocDespues = tx(() -> ordenCompraRepo.findById(oc.getIdOrdenCompra()).orElseThrow());
        assertThat(ocDespues.getEstado()).isEqualTo("SOLICITADA");
    }

    @Test
    @DisplayName("Recepcion rechaza lineas duplicadas en la misma solicitud")
    void recepcionRechazaDuplicados() {
        Usuario usuario = crearUsuario("comp3");
        UnidadMedida und = crearUnidad("Unidad2", "un2");
        Material m1 = crearMaterial(und, "MAT-COMP-3", "5.00000000");
        crearInventarioMaterial(m1, "10");
        Proveedor proveedor = crearProveedor("COMP3");
        OrdenCompra oc = crearOrden(proveedor, m1, "5", "8.00", usuario.getNombreUsuario());
        Integer d1 = primerDetalleId(oc.getIdOrdenCompra());

        assertThatThrownBy(() -> compraService.registrarRecepcion(oc.getIdOrdenCompra(), "FAC-DUP", "dup",
                List.of(d1, d1), List.of("2", "1"), usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicadas");

        assertThat(tx(() -> inventarioMaterialRepo.findByMaterialIdMaterial(m1.getIdMaterial()).orElseThrow().getStockActual()))
                .isEqualByComparingTo("10");
    }

    @Test
    @DisplayName("Salida de material con stock insuficiente falla y no altera inventario")
    void salidaStockInsuficienteNoAltera() {
        Usuario usuario = crearUsuario("comp4");
        UnidadMedida und = crearUnidad("Unidad3", "un3");
        Material m1 = crearMaterial(und, "MAT-COMP-4", "5.00000000");
        crearInventarioMaterial(m1, "3");

        assertThatThrownBy(() -> materialService.registrarMovimiento(m1.getIdMaterial(), "SALIDA_PRODUCCION",
                new BigDecimal("5"), "test", "PRUEBA", 1, usuario.getNombreUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Stock insuficiente");

        assertThat(tx(() -> inventarioMaterialRepo.findByMaterialIdMaterial(m1.getIdMaterial()).orElseThrow().getStockActual()))
                .isEqualByComparingTo("3");
        assertThat(tx(() -> movimientoMaterialRepo.count())).isZero();
    }
}
