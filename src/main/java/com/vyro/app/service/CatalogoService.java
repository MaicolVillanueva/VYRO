package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class CatalogoService {

    private static final Set<String> FORMATOS_IMAGEN = Set.of("image/jpeg", "image/jpg", "image/png", "image/webp");
    private static final long MAX_IMAGEN_BYTES = 5L * 1024 * 1024;

    private final ModeloRepository modeloRepo;
    private final TallaRepository tallaRepo;
    private final ColorRepository colorRepo;
    private final ProductoVarianteRepository varianteRepo;
    private final InventarioProductoRepository inventarioRepo;
    private final MovimientoProductoRepository movimientoRepo;
    private final UsuarioRepository usuarioRepo;
    private final ReservaService reservaService;
    private final ApplicationEventPublisher eventPublisher;
    private final ReservaStockOutboxTxService outboxTxService;

    public CatalogoService(ModeloRepository modeloRepo,
                           TallaRepository tallaRepo,
                           ColorRepository colorRepo,
                           ProductoVarianteRepository varianteRepo,
                           InventarioProductoRepository inventarioRepo,
                           MovimientoProductoRepository movimientoRepo,
                           UsuarioRepository usuarioRepo,
                           ReservaService reservaService,
                           ApplicationEventPublisher eventPublisher,
                           ReservaStockOutboxTxService outboxTxService) {
        this.modeloRepo = modeloRepo;
        this.tallaRepo = tallaRepo;
        this.colorRepo = colorRepo;
        this.varianteRepo = varianteRepo;
        this.inventarioRepo = inventarioRepo;
        this.movimientoRepo = movimientoRepo;
        this.usuarioRepo = usuarioRepo;
        this.reservaService = reservaService;
        this.eventPublisher = eventPublisher;
        this.outboxTxService = outboxTxService;
    }

    public List<Modelo> listarModelosActivos() {
        return modeloRepo.findByEstadoTrueOrderByNombreAsc();
    }

    public List<Talla> listarTallasActivas() {
        List<Talla> lista = new ArrayList<>(tallaRepo.findByEstadoTrueOrderByOrdenAsc());
        lista.sort(this::compararTallas);
        return lista;
    }

    public List<Color> listarColoresActivos() {
        return colorRepo.findByEstadoTrueOrderByNombreAsc();
    }

    public List<InventarioProducto> listarInventario() {
        return inventarioRepo.findAllByOrderByVarianteModeloNombreAscVarianteTallaOrdenAsc();
    }

    public List<MovimientoProducto> listarUltimosMovimientos() {
        return movimientoRepo.findTop20ByOrderByFechaDesc();
    }

    /**
     * Construye el Cuadro de Tallas (Matriz Color x Talla) agrupado por cada modelo activo.
     */
    public List<ModeloMatrizDto> construirMatricesPorModelo() {
        List<Modelo> modelos = listarModelosActivos();
        List<InventarioProducto> inventarios = listarInventario();

        Map<Integer, List<InventarioProducto>> porModelo = new HashMap<>();
        for (InventarioProducto inv : inventarios) {
            if (inv.getVariante() != null && inv.getVariante().getModelo() != null) {
                porModelo.computeIfAbsent(inv.getVariante().getModelo().getIdModelo(), k -> new ArrayList<>())
                         .add(inv);
            }
        }

        List<ModeloMatrizDto> resultado = new ArrayList<>();

        for (Modelo mdl : modelos) {
            List<InventarioProducto> invsModelo = porModelo.getOrDefault(mdl.getIdModelo(), List.of());

            // Tallas distintas de este modelo, ordenadas numéricamente
            Map<Integer, Talla> mapaTallas = new LinkedHashMap<>();
            Map<Integer, Color> mapaColores = new LinkedHashMap<>();
            Map<String, InventarioProducto> mapaCelda = new HashMap<>();

            for (InventarioProducto inv : invsModelo) {
                ProductoVariante v = inv.getVariante();
                mapaTallas.put(v.getTalla().getIdTalla(), v.getTalla());
                mapaColores.put(v.getColor().getIdColor(), v.getColor());
                mapaCelda.put(v.getColor().getIdColor() + "-" + v.getTalla().getIdTalla(), inv);
            }

            List<Talla> tallasModelo = new ArrayList<>(mapaTallas.values());
            tallasModelo.sort(this::compararTallas);

            List<Color> coloresModelo = new ArrayList<>(mapaColores.values());
            coloresModelo.sort(Comparator.comparing(Color::getNombre, String.CASE_INSENSITIVE_ORDER));

            int[] totalesCol = new int[tallasModelo.size()];
            int totalModelo = 0;
            int totalAgotadas = 0;
            List<FilaColorDto> filas = new ArrayList<>();

            for (Color clr : coloresModelo) {
                List<CeldaTallaDto> celdas = new ArrayList<>();
                int totalColor = 0;
                String imgColor = null;
                BigDecimal precioColor = mdl.getPrecioBase();

                for (int i = 0; i < tallasModelo.size(); i++) {
                    Talla tal = tallasModelo.get(i);
                    InventarioProducto inv = mapaCelda.get(clr.getIdColor() + "-" + tal.getIdTalla());

                    if (inv != null) {
                        ProductoVariante v = inv.getVariante();
                        int stock = inv.getStockActual() != null ? inv.getStockActual() : 0;
                        int minimo = inv.getStockMinimo() != null ? inv.getStockMinimo() : 0;

                        if (imgColor == null && v.getImagenEfectiva() != null && !v.getImagenEfectiva().isBlank()) {
                            imgColor = v.getImagenEfectiva();
                        }
                        if (v.getPrecioEfectivo() != null) {
                            precioColor = v.getPrecioEfectivo();
                        }

                        totalColor += stock;
                        totalesCol[i] += stock;
                        totalModelo += stock;
                        if (stock == 0) totalAgotadas++;

                        celdas.add(new CeldaTallaDto(
                                v.getIdVariante(),
                                tal.getIdTalla(),
                                tal.getNombre(),
                                v.getCodigoSku(),
                                stock,
                                minimo,
                                true,
                                stock > 0 && stock <= minimo,
                                stock == 0
                        ));
                    } else {
                        celdas.add(new CeldaTallaDto(
                                null,
                                tal.getIdTalla(),
                                tal.getNombre(),
                                null,
                                null,
                                null,
                                false,
                                false,
                                false
                        ));
                    }
                }

                if (imgColor == null) {
                    imgColor = mdl.getImagenUrl();
                }

                filas.add(new FilaColorDto(clr, imgColor, precioColor, celdas, totalColor));
            }

            List<Integer> totalesPorTalla = new ArrayList<>();
            for (int t : totalesCol) {
                totalesPorTalla.add(t);
            }

            resultado.add(new ModeloMatrizDto(
                    mdl,
                    tallasModelo,
                    filas,
                    totalesPorTalla,
                    totalModelo,
                    filas.size(),
                    totalAgotadas
            ));
        }

        return resultado;
    }

    @Transactional
    public String crearTallas(String nombreUnico, Integer rangoDesde, Integer rangoHasta) {
        // Caso 1: Crear un rango completo (ej. del 26 al 34)
        if (rangoDesde != null && rangoHasta != null) {
            if (rangoDesde < 15 || rangoHasta > 60 || rangoDesde > rangoHasta) {
                throw new IllegalArgumentException("Ingresa un rango válido de tallas (por ejemplo del 26 al 34).");
            }
            if ((rangoHasta - rangoDesde) > 30) {
                throw new IllegalArgumentException("Puedes crear hasta 30 tallas por vez.");
            }
            int creadas = 0;
            int existentes = 0;
            for (int num = rangoDesde; num <= rangoHasta; num++) {
                String nom = String.valueOf(num);
                if (tallaRepo.existsByNombreIgnoreCase(nom)) {
                    existentes++;
                    continue;
                }
                Talla t = new Talla();
                t.setNombre(nom);
                t.setOrden(calcularOrdenTalla(nom));
                t.setEstado(true);
                tallaRepo.save(t);
                creadas++;
            }
            if (creadas == 0) {
                throw new IllegalArgumentException("Todas las tallas de ese rango ya estaban registradas.");
            }
            return existentes > 0
                    ? "Se agregaron " + creadas + " talla(s) nueva(s) (" + existentes + " ya existían)."
                    : "Se agregaron " + creadas + " talla(s) nueva(s) correctamente.";
        }

        // Caso 2: Crear una talla individual (ej. 44, 35.5 o S)
        String nomLimpio = nombreUnico != null ? nombreUnico.trim().toUpperCase() : "";
        if (nomLimpio.isEmpty()) {
            throw new IllegalArgumentException("Escribe una talla o completa el rango (Desde / Hasta).");
        }
        if (nomLimpio.length() > 10) {
            throw new IllegalArgumentException("La talla no puede superar los 10 caracteres.");
        }
        if (tallaRepo.existsByNombreIgnoreCase(nomLimpio)) {
            throw new IllegalArgumentException("La talla " + nomLimpio + " ya existe.");
        }

        Talla t = new Talla();
        t.setNombre(nomLimpio);
        t.setOrden(calcularOrdenTalla(nomLimpio));
        t.setEstado(true);
        tallaRepo.save(t);
        return "Talla " + nomLimpio + " agregada correctamente.";
    }

    @Transactional
    public void crearColor(String nombre, Integer cantidadTonos, String hex1, String hex2, String hex3) {
        String nombreLimpio = nombre.trim();
        if (nombreLimpio.isEmpty()) {
            throw new IllegalArgumentException("El nombre del color es obligatorio.");
        }
        if (colorRepo.existsByNombreIgnoreCase(nombreLimpio)) {
            throw new IllegalArgumentException("Ya existe un color llamado " + nombreLimpio);
        }

        int tonos = (cantidadTonos != null && cantidadTonos >= 1 && cantidadTonos <= 3) ? cantidadTonos : 1;
        StringBuilder hex = new StringBuilder(limpiarHex(hex1));
        if (tonos >= 2) {
            hex.append(",").append(limpiarHex(hex2));
        }
        if (tonos == 3) {
            hex.append(",").append(limpiarHex(hex3));
        }

        Color color = new Color();
        color.setNombre(nombreLimpio);
        color.setCodigoHex(hex.toString());
        color.setEstado(true);
        colorRepo.save(color);
    }

    @Transactional
    public void guardarModelo(Integer idModelo, String codigo, String nombre, String descripcion,
                              BigDecimal precioBase, MultipartFile imagen,
                              boolean quitarImagen, boolean actualizarPrecioVariantes) {
        guardarModelo(idModelo, codigo, nombre, descripcion, precioBase, "PAR", imagen,
                quitarImagen, actualizarPrecioVariantes);
    }

    @Transactional
    public void guardarModelo(Integer idModelo, String codigo, String nombre, String descripcion,
                              BigDecimal precioBase, String basePrecioVenta, MultipartFile imagen,
                              boolean quitarImagen, boolean actualizarPrecioVariantes) {
        String codLimpio = codigo != null ? codigo.trim().toUpperCase() : "";
        String nomLimpio = nombre != null ? nombre.trim() : "";

        if (codLimpio.isEmpty() || nomLimpio.isEmpty()) {
            throw new IllegalArgumentException("El código y el nombre del modelo son obligatorios.");
        }
        if (precioBase == null || precioBase.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El precio base no puede ser negativo.");
        }

        Optional<Modelo> existente = modeloRepo.findByCodigoIgnoreCase(codLimpio);
        if (existente.isPresent() && !existente.get().getIdModelo().equals(idModelo)) {
            throw new IllegalArgumentException("Ya existe otro modelo con el código " + codLimpio);
        }

        Modelo modelo = (idModelo != null)
                ? modeloRepo.findById(idModelo)
                    .orElseThrow(() -> new IllegalArgumentException("Modelo no encontrado."))
                : new Modelo();

        String base = "DOCENA".equalsIgnoreCase(basePrecioVenta) ? "DOCENA" : "PAR";
        BigDecimal precioPorPar = "DOCENA".equals(base)
                ? com.vyro.app.util.PrecioVentaCalculator.precioPorPar(precioBase, base)
                : precioBase.setScale(8, java.math.RoundingMode.HALF_UP);
        BigDecimal precioDocena = "DOCENA".equals(base)
                ? precioBase.setScale(2, java.math.RoundingMode.HALF_UP)
                : precioPorPar.multiply(java.math.BigDecimal.valueOf(12))
                        .setScale(2, java.math.RoundingMode.HALF_UP);

        modelo.setCodigo(codLimpio);
        modelo.setNombre(nomLimpio);
        modelo.setDescripcion(descripcion != null && !descripcion.isBlank() ? descripcion.trim() : null);
        modelo.setPrecioBase(precioPorPar);
        modelo.setBasePrecioVenta(base);
        modelo.setPrecioDocena(precioDocena);

        if (idModelo == null) {
            modelo.setEstado(true);
        }

        String nuevaImagen = guardarImagenSiExiste(imagen);
        if (nuevaImagen != null) {
            modelo.setImagenUrl(nuevaImagen);
        } else if (quitarImagen && idModelo != null) {
            modelo.setImagenUrl(null);
        }

        modelo = modeloRepo.save(modelo);

        // Si el usuario marcó aplicar el nuevo precio base a todas las tallas del modelo
        if (idModelo != null && actualizarPrecioVariantes) {
            for (ProductoVariante v : varianteRepo.findByModeloIdModelo(modelo.getIdModelo())) {
                v.setPrecioVenta(null); // Al quedar null, hereda automáticamente el precioBase del modelo
                varianteRepo.save(v);
            }
        }
    }

    @Transactional
    public String crearVariantes(Integer idModelo, List<Integer> tallaIds, Integer idColor,
                                 String codigoSku, BigDecimal precioVenta,
                                 Integer stockMinimo, Integer stockInicial,
                                 MultipartFile imagen, String nombreUsuario) {
        if (tallaIds == null || tallaIds.isEmpty()) {
            throw new IllegalArgumentException("Selecciona al menos una talla para agregar.");
        }
        if (precioVenta != null && precioVenta.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El precio de venta no puede ser negativo.");
        }
        int minimo = (stockMinimo != null) ? stockMinimo : 5;
        if (minimo < 0) {
            throw new IllegalArgumentException("El aviso de stock mínimo no puede ser negativo.");
        }
        int inicial = (stockInicial != null) ? stockInicial : 0;
        if (inicial < 0) {
            throw new IllegalArgumentException("El stock inicial no puede ser negativo.");
        }

        Modelo modelo = modeloRepo.findById(idModelo)
                .orElseThrow(() -> new IllegalArgumentException("Modelo no encontrado."));
        Color color = colorRepo.findById(idColor)
                .orElseThrow(() -> new IllegalArgumentException("Color no encontrado."));

        Usuario usuario = (inicial > 0 && nombreUsuario != null)
                ? usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario).orElse(null)
                : null;

        String rutaImagen = guardarImagenSiExiste(imagen);
        boolean variasTallas = tallaIds.size() > 1;
        int creadas = 0;
        int omitidas = 0;

        for (Integer idTalla : tallaIds) {
            if (varianteRepo.existsByModeloIdModeloAndTallaIdTallaAndColorIdColor(idModelo, idTalla, idColor)) {
                if (!variasTallas) {
                    throw new IllegalArgumentException("Esa combinación de Modelo + Talla + Color ya existe.");
                }
                omitidas++;
                continue;
            }

            Talla talla = tallaRepo.findById(idTalla)
                    .orElseThrow(() -> new IllegalArgumentException("Talla no encontrada."));

            String sku = (!variasTallas && codigoSku != null && !codigoSku.isBlank())
                    ? codigoSku.trim().toUpperCase()
                    : generarSkuAutomatico(modelo, talla, color);

            if (varianteRepo.existsByCodigoSkuIgnoreCase(sku)) {
                sku = sku + "-" + (System.currentTimeMillis() % 1000);
            }

            ProductoVariante variante = new ProductoVariante();
            variante.setModelo(modelo);
            variante.setTalla(talla);
            variante.setColor(color);
            variante.setCodigoSku(sku);
            variante.setPrecioVenta(precioVenta != null
                    ? precioVenta.setScale(8, java.math.RoundingMode.HALF_UP)
                    : null);
            variante.setImagenUrl(rutaImagen);
            variante.setEstado(true);
            variante = varianteRepo.save(variante);

            InventarioProducto inv = new InventarioProducto();
            inv.setVariante(variante);
            inv.setStockActual(inicial);
            inv.setStockMinimo(minimo);
            inv.setFechaActualizacion(LocalDateTime.now());
            inventarioRepo.save(inv);

            if (inicial > 0 && usuario != null) {
                MovimientoProducto mov = new MovimientoProducto();
                mov.setVariante(variante);
                mov.setUsuario(usuario);
                mov.setTipoMovimiento("ENTRADA_AJUSTE");
                mov.setCantidad(inicial);
                mov.setStockAnterior(0);
                mov.setStockNuevo(inicial);
                mov.setMotivo("Stock inicial al registrar talla");
                mov.setTipoReference("MANUAL");
                movimientoRepo.save(mov);
            }

            creadas++;
        }

        if (creadas == 0) {
            throw new IllegalArgumentException("Todas las tallas seleccionadas ya existían para ese modelo y color.");
        }
        return omitidas > 0
                ? "Se agregaron " + creadas + " talla(s) al modelo " + modelo.getNombre() + " (" + omitidas + " ya existían)."
                : "Se agregaron " + creadas + " talla(s) al modelo " + modelo.getNombre() + " correctamente.";
    }

    @Transactional
    public void registrarMovimiento(Integer idVariante, String tipoMovimiento,
                                    Integer cantidad, String motivo, String nombreUsuario) {
        if (cantidad == null || cantidad <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor a cero.");
        }

        InventarioProducto inv = inventarioRepo.findByVarianteIdVarianteForUpdate(idVariante)
                .orElseThrow(() -> new IllegalArgumentException("Inventario no encontrado para esa zapatilla."));

        Usuario usuario = usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        int stockAnterior = inv.getStockActual();
        int stockNuevo;

        if ("SALIDA_AJUSTE".equals(tipoMovimiento) || "SALIDA_ENTREGA_PEDIDO".equals(tipoMovimiento)) {
            if (stockAnterior < cantidad) {
                throw new IllegalArgumentException("Stock insuficiente. Disponible actual: " + stockAnterior + " pares.");
            }
            if ("SALIDA_AJUSTE".equals(tipoMovimiento)) {
                int reservado = reservaService.reservadoActivoDeOtros(idVariante, null);
                int disponible = Math.max(stockAnterior - reservado, 0);
                if (cantidad > disponible) {
                    throw new IllegalArgumentException(
                            "No se puede retirar stock reservado. Disponible libre: " + disponible
                            + " pares; reservados para pedidos: " + reservado + " pares.");
                }
            }
            stockNuevo = stockAnterior - cantidad;
        } else if ("ENTRADA_PRODUCCION".equals(tipoMovimiento) || "ENTRADA_AJUSTE".equals(tipoMovimiento)) {
            stockNuevo = stockAnterior + cantidad;
        } else {
            throw new IllegalArgumentException("Tipo de movimiento no válido.");
        }

        inv.setStockActual(stockNuevo);
        inv.setFechaActualizacion(LocalDateTime.now());
        inventarioRepo.save(inv);

        MovimientoProducto mov = new MovimientoProducto();
        mov.setVariante(inv.getVariante());
        mov.setUsuario(usuario);
        mov.setTipoMovimiento(tipoMovimiento);
        mov.setCantidad(cantidad);
        mov.setStockAnterior(stockAnterior);
        mov.setStockNuevo(stockNuevo);
        mov.setMotivo(motivo != null && !motivo.isBlank() ? motivo.trim() : "Movimiento manual");
        mov.setTipoReference("MANUAL");
        mov = movimientoRepo.save(mov);

        // Al ingresar stock se registra outbox en la misma tx y se publica evento.
        // El listener AFTER_COMMIT lo procesa; si la app cae, el recovery lo retoma.
        if ("ENTRADA_PRODUCCION".equals(tipoMovimiento) || "ENTRADA_AJUSTE".equals(tipoMovimiento)) {
            com.vyro.app.entity.OutboxReservaStock outbox = outboxTxService.crearSiNoExiste(
                    mov.getIdMovimientoProducto(), idVariante, tipoMovimiento);
            eventPublisher.publishEvent(new InventarioIngresoConfirmadoEvent(
                    outbox.getIdOutbox(), mov.getIdMovimientoProducto(), idVariante, tipoMovimiento));
        }
    }

    private int calcularOrdenTalla(String nombre) {
        Double num = intentarParsearNumero(nombre);
        if (num != null) {
            return (int) Math.round(num * 10);
        }
        return tallaRepo.findTopByOrderByOrdenDesc()
                .map(t -> (t.getOrden() != null ? t.getOrden() : 0) + 10)
                .orElse(1000);
    }

    private int compararTallas(Talla a, Talla b) {
        Double numA = intentarParsearNumero(a.getNombre());
        Double numB = intentarParsearNumero(b.getNombre());
        if (numA != null && numB != null) {
            return Double.compare(numA, numB);
        }
        if (numA != null) return -1;
        if (numB != null) return 1;
        int ordA = a.getOrden() != null ? a.getOrden() : 0;
        int ordB = b.getOrden() != null ? b.getOrden() : 0;
        int cmp = Integer.compare(ordA, ordB);
        return cmp != 0 ? cmp : a.getNombre().compareToIgnoreCase(b.getNombre());
    }

    private Double intentarParsearNumero(String texto) {
        if (texto == null) return null;
        try {
            return Double.parseDouble(texto.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String guardarImagenSiExiste(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            return null;
        }
        String nombreOriginal = archivo.getOriginalFilename() == null ? "" : archivo.getOriginalFilename();
        String nombreLimpio = nombreOriginal.replace("\\", "/");
        if (nombreLimpio.contains("..") || nombreLimpio.contains("/") ) {
            throw new IllegalArgumentException("El nombre del archivo de imagen no es válido.");
        }
        String extensionNombre = extensionSegura(nombreLimpio);
        String tipo = archivo.getContentType() == null ? "" : archivo.getContentType().toLowerCase(Locale.ROOT);
        if (!FORMATOS_IMAGEN.contains(tipo)) {
            throw new IllegalArgumentException("Solo se permiten imágenes JPG, PNG o WEBP.");
        }
        if (archivo.getSize() > MAX_IMAGEN_BYTES) {
            throw new IllegalArgumentException("La imagen supera el tamaño máximo permitido de 5 MB.");
        }
        try {
            byte[] bytes = archivo.getBytes();
            String extensionReal = detectarFormatoImagen(bytes);
            if (extensionReal == null) {
                throw new IllegalArgumentException("El archivo no es una imagen JPG, PNG o WEBP válida.");
            }
            if (!extensionReal.equals(extensionNombre) && !(".jpg".equals(extensionReal) && ".jpeg".equals(extensionNombre))) {
                // Permitimos solo cuando la extensión declarada coincide con el contenido real.
                // Para JPEG aceptamos .jpg/.jpeg.
                throw new IllegalArgumentException("La extensión del archivo no coincide con el contenido real de la imagen.");
            }
            if (!tipoCorresponde(tipo, extensionReal)) {
                throw new IllegalArgumentException("El tipo de imagen declarado no coincide con el contenido real.");
            }

            Path carpeta = Path.of("uploads", "zapatillas").toAbsolutePath().normalize();
            Files.createDirectories(carpeta);
            String nombreArchivo = UUID.randomUUID() + extensionReal;
            Path destino = carpeta.resolve(nombreArchivo).normalize();
            if (!destino.startsWith(carpeta)) {
                throw new IllegalArgumentException("Ruta de imagen no permitida.");
            }
            Files.write(destino, bytes, StandardOpenOption.CREATE_NEW);
            return "/uploads/zapatillas/" + nombreArchivo;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo guardar la imagen en el disco.");
        }
    }

    private String extensionSegura(String nombreArchivo) {
        int punto = nombreArchivo.lastIndexOf('.');
        if (punto < 0 || punto == nombreArchivo.length() - 1) {
            throw new IllegalArgumentException("La imagen debe tener una extensión válida (.jpg, .jpeg, .png, .webp).");
        }
        String ext = nombreArchivo.substring(punto).toLowerCase(Locale.ROOT);
        return switch (ext) {
            case ".jpg", ".jpeg", ".png", ".webp" -> ext;
            default -> throw new IllegalArgumentException("Solo se permiten imágenes JPG, PNG o WEBP.");
        };
    }

    private boolean tipoCorresponde(String tipo, String extensionReal) {
        return switch (extensionReal) {
            case ".png" -> "image/png".equals(tipo);
            case ".webp" -> "image/webp".equals(tipo);
            case ".jpg" -> "image/jpeg".equals(tipo) || "image/jpg".equals(tipo);
            default -> false;
        };
    }

    private String detectarFormatoImagen(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        // PNG
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return ".png";
        }
        // JPEG
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        // WEBP: RIFF????WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return ".webp";
        }
        return null;
    }

    private String limpiarHex(String hex) {
        if (hex == null || !hex.matches("^#[0-9A-Fa-f]{6}$")) {
            return "#000000";
        }
        return hex.toUpperCase();
    }

    private String generarSkuAutomatico(Modelo modelo, Talla talla, Color color) {
        String[] palabras = color.getNombre().trim().split("[\\s/\\-]+");
        StringBuilder sufijo = new StringBuilder();
        for (String p : palabras) {
            String limpia = p.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
            if (!limpia.isEmpty()) {
                sufijo.append(limpia.length() > 3 ? limpia.substring(0, 3) : limpia);
            }
        }
        String codColor = sufijo.length() > 9 ? sufijo.substring(0, 9) : sufijo.toString();
        return modelo.getCodigo().toUpperCase() + "-" + talla.getNombre() + "-" + codColor;
    }

    // DTOs para el Cuadro de Tallas (Matriz Color x Talla)
    public record CeldaTallaDto(
            Integer idVariante,
            Integer idTalla,
            String nombreTalla,
            String sku,
            Integer stock,
            Integer stockMinimo,
            boolean existe,
            boolean stockBajo,
            boolean agotado
    ) {}

    public record FilaColorDto(
            Color color,
            String imagenUrl,
            BigDecimal precioReferencia,
            List<CeldaTallaDto> celdas,
            int totalColor
    ) {}

    public record ModeloMatrizDto(
            Modelo modelo,
            List<Talla> tallas,
            List<FilaColorDto> filas,
            List<Integer> totalesPorTalla,
            int totalModelo,
            int totalColores,
            int totalTallasAgotadas
    ) {}
}