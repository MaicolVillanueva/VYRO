package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class MaterialService {

    private final UnidadMedidaRepository unidadRepo;
    private final MaterialRepository materialRepo;
    private final InventarioMaterialRepository inventarioRepo;
    private final MovimientoMaterialRepository movimientoRepo;
    private final ProveedorRepository proveedorRepo;
    private final ProveedorMaterialRepository proveedorMaterialRepo;
    private final UsuarioRepository usuarioRepo;
    private final FichaTecnicaRepository fichaRepo;
    private final ConsumoMaterialLoteRepository consumoRepo;
    private final RequerimientoMaterialOpRepository requerimientoRepo;

    public MaterialService(UnidadMedidaRepository unidadRepo,
                           MaterialRepository materialRepo,
                           InventarioMaterialRepository inventarioRepo,
                           MovimientoMaterialRepository movimientoRepo,
                           ProveedorRepository proveedorRepo,
                           ProveedorMaterialRepository proveedorMaterialRepo,
                           UsuarioRepository usuarioRepo,
                           FichaTecnicaRepository fichaRepo,
                           ConsumoMaterialLoteRepository consumoRepo,
                           RequerimientoMaterialOpRepository requerimientoRepo) {
        this.unidadRepo = unidadRepo;
        this.materialRepo = materialRepo;
        this.inventarioRepo = inventarioRepo;
        this.movimientoRepo = movimientoRepo;
        this.proveedorRepo = proveedorRepo;
        this.proveedorMaterialRepo = proveedorMaterialRepo;
        this.usuarioRepo = usuarioRepo;
        this.fichaRepo = fichaRepo;
        this.consumoRepo = consumoRepo;
        this.requerimientoRepo = requerimientoRepo;
    }

    public List<UnidadMedida> listarUnidadesActivas() {
        return unidadRepo.findByEstadoTrueOrderByNombreAsc();
    }

    public List<Material> listarMaterialesActivos() {
        return materialRepo.findByEstadoTrueOrderByNombreAsc();
    }

    public List<InventarioMaterial> listarInventario() {
        return inventarioRepo.findAllByOrderByMaterialNombreAsc();
    }

    public List<MovimientoMaterial> listarUltimosMovimientos() {
        return movimientoRepo.findTop30ByOrderByFechaDesc();
    }

    public List<Proveedor> listarProveedores() {
        return proveedorRepo.findAllByOrderByEstadoDescRazonSocialAsc();
    }

    public List<Proveedor> listarProveedoresActivos() {
        return proveedorRepo.findByEstadoTrueOrderByRazonSocialAsc();
    }

    public Optional<Proveedor> buscarProveedorPorId(Integer id) {
        return proveedorRepo.findById(id);
    }

    public List<ProveedorMaterial> listarRelacionesProveedorMaterial() {
        return proveedorMaterialRepo.findByEstadoTrueOrderByProveedorRazonSocialAscMaterialNombreAsc();
    }

    public Optional<InventarioMaterial> buscarInventarioPorMaterialId(Integer idMaterial) {
        return inventarioRepo.findByMaterialIdMaterial(idMaterial);
    }

    @Transactional
    public void guardarMaterial(Integer idMaterial, String codigo, String nombre, Integer idUnidad,
                                BigDecimal costoPromedio, BigDecimal stockMinimo, String descripcion) {
        guardarMaterial(idMaterial, codigo, nombre, idUnidad, costoPromedio, stockMinimo,
                descripcion, BigDecimal.ZERO, null);
    }

    @Transactional
    public void guardarMaterial(Integer idMaterial, String codigo, String nombre, Integer idUnidad,
                                BigDecimal costoPromedio, BigDecimal stockMinimo, String descripcion,
                                BigDecimal stockInicial, String nombreUsuario) {
        String codLimpio = codigo.trim().toUpperCase();
        Optional<Material> existente = materialRepo.findByCodigoIgnoreCase(codLimpio);
        if (existente.isPresent() && !existente.get().getIdMaterial().equals(idMaterial)) {
            throw new IllegalArgumentException("Ya existe otro material con el código " + codLimpio);
        }

        BigDecimal costo = costoPromedio != null
                ? costoPromedio.setScale(8, java.math.RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal minimo = stockMinimo != null
                ? stockMinimo.setScale(8, java.math.RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal inicial = stockInicial != null
                ? stockInicial.setScale(8, java.math.RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        if (costo.compareTo(BigDecimal.ZERO) < 0 || minimo.compareTo(BigDecimal.ZERO) < 0
                || inicial.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El costo, el stock mínimo y el stock inicial no pueden ser negativos.");
        }

        UnidadMedida unidad = unidadRepo.findById(idUnidad)
                .orElseThrow(() -> new IllegalArgumentException("Unidad de medida no encontrada."));

        if (idMaterial == null) {
            Material mat = new Material();
            mat.setCodigo(codLimpio);
            mat.setNombre(nombre.trim());
            mat.setUnidad(unidad);
            mat.setCostoPromedio(costo);
            mat.setDescripcion(descripcion != null && !descripcion.isBlank() ? descripcion.trim() : null);
            mat.setEstado(true);
            mat = materialRepo.save(mat);

            InventarioMaterial inv = new InventarioMaterial();
            inv.setMaterial(mat);
            inv.setStockActual(BigDecimal.ZERO);
            inv.setStockMinimo(minimo);
            inv.setFechaActualizacion(LocalDateTime.now());
            inventarioRepo.save(inv);

            if (inicial.compareTo(BigDecimal.ZERO) > 0) {
                if (nombreUsuario == null || nombreUsuario.isBlank()) {
                    throw new IllegalArgumentException(
                            "Se necesita un usuario para registrar el stock inicial del material.");
                }
                registrarMovimiento(mat.getIdMaterial(), "ENTRADA_AJUSTE", inicial,
                        "Stock inicial del material", "MANUAL", null, nombreUsuario, costo);
            }
        } else {
            Material mat = materialRepo.findById(idMaterial)
                    .orElseThrow(() -> new IllegalArgumentException("Material no encontrado."));
            if (mat.getUnidad() == null || !mat.getUnidad().getIdUnidad().equals(unidad.getIdUnidad())) {
                validarCambioUnidad(mat, unidad);
            }
            mat.setCodigo(codLimpio);
            mat.setNombre(nombre.trim());
            mat.setUnidad(unidad);
            mat.setCostoPromedio(costo);
            mat.setDescripcion(descripcion != null && !descripcion.isBlank() ? descripcion.trim() : null);
            materialRepo.save(mat);

            InventarioMaterial inv = inventarioRepo.findByMaterialIdMaterial(idMaterial)
                    .orElseThrow(() -> new IllegalArgumentException("Inventario no encontrado."));
            inv.setStockMinimo(minimo);
            inv.setFechaActualizacion(LocalDateTime.now());
            inventarioRepo.save(inv);
        }
    }

    /**
     * Un cambio de unidad puede reinterpretar silenciosamente todos los datos
     * historicos (stock, consumos, fichas y requerimientos). Solo se permite
     * mientras el material no tenga ningun uso registrado.
     */
    private void validarCambioUnidad(Material mat, UnidadMedida nueva) {
        List<String> motivos = new ArrayList<>();
        Integer idMaterial = mat.getIdMaterial();

        boolean tieneStock = inventarioRepo.findByMaterialIdMaterial(idMaterial)
                .map(inv -> inv.getStockActual() != null
                        && inv.getStockActual().compareTo(BigDecimal.ZERO) != 0)
                .orElse(false);
        if (tieneStock) {
            motivos.add("existencias en inventario");
        }
        if (movimientoRepo.existsByMaterialIdMaterial(idMaterial)) {
            motivos.add("movimientos de almacen");
        }
        if (fichaRepo.countDetallesByMaterial(idMaterial) > 0) {
            motivos.add("fichas tecnicas");
        }
        if (consumoRepo.existsByMaterialIdMaterial(idMaterial)) {
            motivos.add("consumos de produccion");
        }
        if (requerimientoRepo.existsByMaterialIdMaterial(idMaterial)) {
            motivos.add("requerimientos de produccion");
        }

        if (!motivos.isEmpty()) {
            throw new IllegalArgumentException(
                    "No se puede cambiar la unidad de medida de '" + mat.getNombre()
                    + "' porque tiene " + String.join(", ", motivos)
                    + ". Crea un material nuevo con la unidad correcta o realiza una conversion explicita.");
        }
    }

    @Transactional
    public void cambiarEstadoMaterial(Integer idMaterial) {
        Material mat = materialRepo.findById(idMaterial)
                .orElseThrow(() -> new IllegalArgumentException("Material no encontrado."));
        mat.setEstado(!Boolean.TRUE.equals(mat.getEstado()));
        materialRepo.save(mat);
    }

    @Transactional
    public void registrarMovimiento(Integer idMaterial, String tipoMovimiento, BigDecimal cantidad,
                                    String motivo, String tipoReferencia, Integer idReferencia,
                                    String nombreUsuario) {
        registrarMovimiento(idMaterial, tipoMovimiento, cantidad, motivo, tipoReferencia,
                idReferencia, nombreUsuario, null);
    }

    @Transactional
    public void registrarMovimiento(Integer idMaterial, String tipoMovimiento, BigDecimal cantidad,
                                    String motivo, String tipoReferencia, Integer idReferencia,
                                    String nombreUsuario, BigDecimal costoUnitario) {
        if (cantidad == null || cantidad.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor a cero.");
        }
        BigDecimal cantidadMovimiento = cantidad.setScale(8, java.math.RoundingMode.HALF_UP);

        InventarioMaterial inv = inventarioRepo.findByMaterialIdMaterialForUpdate(idMaterial)
                .orElseThrow(() -> new IllegalArgumentException("Inventario no encontrado para ese material."));

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        String tipo = tipoMovimiento.trim().toUpperCase();
        BigDecimal stockAnterior = inv.getStockActual();
        BigDecimal stockNuevo;

        if (tipo.startsWith("SALIDA_")) {
            if (stockAnterior.compareTo(cantidadMovimiento) < 0) {
                throw new IllegalArgumentException(
                        "Stock insuficiente de " + inv.getMaterial().getNombre()
                        + " (Disponible: " + stockAnterior.stripTrailingZeros().toPlainString()
                        + " " + inv.getMaterial().getUnidad().getAbreviatura() + ")."
                );
            }
            stockNuevo = stockAnterior.subtract(cantidadMovimiento)
                    .setScale(8, java.math.RoundingMode.HALF_UP);
        } else if (tipo.startsWith("ENTRADA_")) {
            stockNuevo = stockAnterior.add(cantidadMovimiento)
                    .setScale(8, java.math.RoundingMode.HALF_UP);
        } else {
            throw new IllegalArgumentException("Tipo de movimiento no válido.");
        }

        inv.setStockActual(stockNuevo);
        inv.setFechaActualizacion(LocalDateTime.now());
        inventarioRepo.save(inv);

        BigDecimal costoUnit = costoUnitario != null
                ? costoUnitario.setScale(8, java.math.RoundingMode.HALF_UP)
                : (inv.getMaterial().getCostoPromedio() != null
                        ? inv.getMaterial().getCostoPromedio().setScale(8, java.math.RoundingMode.HALF_UP)
                        : BigDecimal.ZERO);

        MovimientoMaterial mov = new MovimientoMaterial();
        mov.setMaterial(inv.getMaterial());
        mov.setUsuario(usuario);
        mov.setTipoMovimiento(tipo);
        mov.setCantidad(cantidadMovimiento);
        mov.setStockAnterior(stockAnterior);
        mov.setStockNuevo(stockNuevo);
        mov.setCostoUnitario(costoUnit);
        mov.setCostoTotal(cantidadMovimiento.multiply(costoUnit)
                .setScale(2, java.math.RoundingMode.HALF_UP));
        mov.setCostoEstimado(false);
        mov.setOrigenDatos("REGISTRADO");
        mov.setMotivo(motivo != null && !motivo.isBlank() ? motivo.trim() : "Movimiento manual");
        mov.setTipoReferencia(tipoReferencia != null ? tipoReferencia : "MANUAL");
        mov.setIdReferencia(idReferencia);
        movimientoRepo.save(mov);
    }

    @Transactional
    public void guardarProveedor(Integer idProveedor, String ruc, String razonSocial,
                                 String telefono, String correo, String direccion) {
        String rucLimpio = ruc.trim();
        Optional<Proveedor> existente = proveedorRepo.findByRuc(rucLimpio);
        if (existente.isPresent() && !existente.get().getIdProveedor().equals(idProveedor)) {
            throw new IllegalArgumentException("Ya existe un proveedor con el RUC/Documento " + rucLimpio);
        }

        Proveedor p = (idProveedor != null)
                ? proveedorRepo.findById(idProveedor)
                    .orElseThrow(() -> new IllegalArgumentException("Proveedor no encontrado."))
                : new Proveedor();

        p.setRuc(rucLimpio);
        p.setRazonSocial(razonSocial.trim());
        p.setTelefono(telefono != null && !telefono.isBlank() ? telefono.trim() : null);
        p.setCorreo(correo != null && !correo.isBlank() ? correo.trim() : null);
        p.setDireccion(direccion != null && !direccion.isBlank() ? direccion.trim() : null);
        proveedorRepo.save(p);
    }

    @Transactional
    public void cambiarEstadoProveedor(Integer idProveedor) {
        Proveedor p = proveedorRepo.findById(idProveedor)
                .orElseThrow(() -> new IllegalArgumentException("Proveedor no encontrado."));
        p.setEstado(!Boolean.TRUE.equals(p.getEstado()));
        proveedorRepo.save(p);
    }

    @Transactional
    public void vincularProveedorMaterial(Integer idProveedor, Integer idMaterial,
                                          BigDecimal precioReferencia, Integer tiempoEntregaDias) {
        if (precioReferencia != null && precioReferencia.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El precio de referencia no puede ser negativo.");
        }
        if (tiempoEntregaDias != null && tiempoEntregaDias < 0) {
            throw new IllegalArgumentException("El tiempo de entrega no puede ser negativo.");
        }

        Proveedor proveedor = proveedorRepo.findById(idProveedor)
                .orElseThrow(() -> new IllegalArgumentException("Proveedor no encontrado."));
        Material material = materialRepo.findById(idMaterial)
                .orElseThrow(() -> new IllegalArgumentException("Material no encontrado."));

        ProveedorMaterial pm = proveedorMaterialRepo
                .findByProveedorIdProveedorAndMaterialIdMaterial(idProveedor, idMaterial)
                .orElseGet(ProveedorMaterial::new);

        pm.setProveedor(proveedor);
        pm.setMaterial(material);
        pm.setPrecioReferencia(precioReferencia);
        pm.setTiempoEntregaDias(tiempoEntregaDias);
        pm.setEstado(true);
        proveedorMaterialRepo.save(pm);
    }
}