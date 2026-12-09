package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.ClienteRepository;
import com.vyro.app.repository.PedidoRepository;
import com.vyro.app.repository.VentaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepo;
    private final VentaRepository ventaRepo;
    private final PedidoRepository pedidoRepo;

    public ClienteService(ClienteRepository clienteRepo,
                          VentaRepository ventaRepo,
                          PedidoRepository pedidoRepo) {
        this.clienteRepo = clienteRepo;
        this.ventaRepo = ventaRepo;
        this.pedidoRepo = pedidoRepo;
    }

    public List<Cliente> listarTodos() {
        return clienteRepo.findAllByOrderByEstadoDescNombreRazonSocialAsc();
    }

    public List<Cliente> listarActivos() {
        return clienteRepo.findByEstadoTrueOrderByNombreRazonSocialAsc();
    }

    public Optional<Cliente> buscarPorId(Integer id) {
        return clienteRepo.findById(id);
    }

    /**
     * Calcula el resumen comercial de todos los clientes para el directorio y el ranking.
     */
    public Map<Integer, ResumenClienteDto> mapearResumenesComerciales() {
        List<Cliente> clientes = listarTodos();
        List<Venta> ventasActivas = ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");
        List<Pedido> todosPedidos = pedidoRepo.findAllByOrderByFechaPedidoDesc();

        Map<Integer, List<Venta>> ventasPorCliente = new HashMap<>();
        for (Venta v : ventasActivas) {
            ventasPorCliente.computeIfAbsent(v.getCliente().getIdCliente(), k -> new ArrayList<>()).add(v);
        }

        Map<Integer, List<Pedido>> pedidosPorCliente = new HashMap<>();
        for (Pedido p : todosPedidos) {
            pedidosPorCliente.computeIfAbsent(p.getCliente().getIdCliente(), k -> new ArrayList<>()).add(p);
        }

        Map<Integer, ResumenClienteDto> mapa = new LinkedHashMap<>();
        for (Cliente cli : clientes) {
            List<Venta> vCli = ventasPorCliente.getOrDefault(cli.getIdCliente(), List.of());
            List<Pedido> pCli = pedidosPorCliente.getOrDefault(cli.getIdCliente(), List.of());
            mapa.put(cli.getIdCliente(), construirResumen(cli, vCli, pCli));
        }
        return mapa;
    }

    /**
     * Ranking ordenado por monto total comprado y luego por pares acumulados.
     */
    public List<ResumenClienteDto> obtenerRankingClientes(Map<Integer, ResumenClienteDto> mapaResumenes) {
        return mapaResumenes.values().stream()
                .sorted(Comparator
                        .comparing(ResumenClienteDto::totalComprado, Comparator.reverseOrder())
                        .thenComparing(ResumenClienteDto::totalPares, Comparator.reverseOrder())
                        .thenComparing(r -> r.cliente().getNombreRazonSocial(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * Construye el perfil comercial completo y estado de cuenta de un cliente.
     */
    public PerfilClienteDto obtenerPerfilComercial(Integer idCliente) {
        Cliente cliente = clienteRepo.findById(idCliente)
                .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado."));

        List<Venta> ventas = ventaRepo.findByClienteIdClienteAndEstadoOrderByFechaDesc(idCliente, "ACTIVA");
        List<Pedido> pedidos = pedidoRepo.findByClienteIdClienteOrderByFechaPedidoDesc(idCliente);
        ResumenClienteDto resumen = construirResumen(cliente, ventas, pedidos);

        int ventasPagadas = 0;
        int ventasPendientes = 0;
        int ventasVencidas = 0;
        List<PagoCliente> pagos = new ArrayList<>();

        for (Venta v : ventas) {
            String est = v.getEstadoCalculado();
            if ("PAGADO".equals(est)) ventasPagadas++;
            else if ("VENCIDO".equals(est)) ventasVencidas++;
            else ventasPendientes++;

            if (v.getPagos() != null) {
                pagos.addAll(v.getPagos());
            }
        }
        pagos.sort(Comparator.comparing(PagoCliente::getFecha, Comparator.reverseOrder()));

        BigDecimal ticketPromedio = resumen.cantidadVentas() > 0
                ? resumen.totalComprado().divide(BigDecimal.valueOf(resumen.cantidadVentas()), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal promedioPares = resumen.cantidadVentas() > 0
                ? BigDecimal.valueOf(resumen.totalPares()).divide(BigDecimal.valueOf(resumen.cantidadVentas()), 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        // Preferencias: usa ventas reales; si aún no tiene ventas, analiza sus pedidos activos
        Map<String, Integer> mapModelos = new HashMap<>();
        Map<String, String> imgModelos = new HashMap<>();
        Map<String, Integer> mapTallas = new HashMap<>();
        Map<String, Integer> mapColores = new HashMap<>();
        Map<String, String> swatchColores = new HashMap<>();
        int baseTotalPares = 0;

        if (!ventas.isEmpty()) {
            for (Venta v : ventas) {
                for (DetalleVenta d : v.getDetalles()) {
                    ProductoVariante pv = d.getVariante();
                    int cant = d.getCantidad();
                    baseTotalPares += cant;

                    String nomMod = pv.getModelo().getNombre();
                    mapModelos.merge(nomMod, cant, Integer::sum);
                    imgModelos.putIfAbsent(nomMod, pv.getImagenEfectiva() != null ? pv.getImagenEfectiva() : "");

                    mapTallas.merge(pv.getTalla().getNombre(), cant, Integer::sum);

                    String nomCol = pv.getColor().getNombre();
                    mapColores.merge(nomCol, cant, Integer::sum);
                    swatchColores.putIfAbsent(nomCol, pv.getColor().getEstiloSwatch());
                }
            }
        } else {
            for (Pedido p : pedidos) {
                if ("CANCELADO".equals(p.getEstado())) continue;
                for (DetallePedido d : p.getDetalles()) {
                    ProductoVariante pv = d.getVariante();
                    int cant = d.getCantidad();
                    baseTotalPares += cant;

                    String nomMod = pv.getModelo().getNombre();
                    mapModelos.merge(nomMod, cant, Integer::sum);
                    imgModelos.putIfAbsent(nomMod, pv.getImagenEfectiva() != null ? pv.getImagenEfectiva() : "");

                    mapTallas.merge(pv.getTalla().getNombre(), cant, Integer::sum);

                    String nomCol = pv.getColor().getNombre();
                    mapColores.merge(nomCol, cant, Integer::sum);
                    swatchColores.putIfAbsent(nomCol, pv.getColor().getEstiloSwatch());
                }
            }
        }

        final int divisorPares = Math.max(baseTotalPares, 1);

        List<ItemPreferenciaDto> topModelos = mapModelos.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5)
                .map(e -> new ItemPreferenciaDto(
                        e.getKey(),
                        imgModelos.getOrDefault(e.getKey(), ""),
                        e.getValue(),
                        Math.min(100, (int) Math.round(e.getValue() * 100.0 / divisorPares))
                ))
                .toList();

        List<ItemPreferenciaDto> topTallas = mapTallas.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(6)
                .map(e -> new ItemPreferenciaDto(
                        "Talla " + e.getKey(),
                        "",
                        e.getValue(),
                        Math.min(100, (int) Math.round(e.getValue() * 100.0 / divisorPares))
                ))
                .toList();

        List<ItemPreferenciaDto> topColores = mapColores.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5)
                .map(e -> new ItemPreferenciaDto(
                        e.getKey(),
                        swatchColores.getOrDefault(e.getKey(), "background: #64748b;"),
                        e.getValue(),
                        Math.min(100, (int) Math.round(e.getValue() * 100.0 / divisorPares))
                ))
                .toList();

        String recomendacion = construirRecomendacion(cliente, resumen, topModelos, topTallas);

        return new PerfilClienteDto(
                cliente,
                resumen,
                ticketPromedio,
                promedioPares,
                ventasPagadas,
                ventasPendientes,
                ventasVencidas,
                topModelos,
                topTallas,
                topColores,
                ventas,
                pedidos,
                pagos,
                recomendacion
        );
    }

    private ResumenClienteDto construirResumen(Cliente cli, List<Venta> ventas, List<Pedido> pedidos) {
        BigDecimal totalComprado = BigDecimal.ZERO;
        BigDecimal totalPagado = BigDecimal.ZERO;
        BigDecimal deudaActual = BigDecimal.ZERO;
        BigDecimal deudaVencida = BigDecimal.ZERO;
        int totalPares = 0;

        for (Venta v : ventas) {
            totalComprado = totalComprado.add(v.getTotal());
            totalPagado = totalPagado.add(v.getTotalPagado());
            BigDecimal saldo = v.getSaldoPendiente();
            deudaActual = deudaActual.add(saldo);
            if ("VENCIDO".equals(v.getEstadoCalculado())) {
                deudaVencida = deudaVencida.add(saldo);
            }
            totalPares += v.getTotalPares();
        }

        BigDecimal limite = cli.getLimiteCredito() != null ? cli.getLimiteCredito() : BigDecimal.ZERO;
        BigDecimal creditoDisponible = limite.subtract(deudaActual).max(BigDecimal.ZERO);
        int usoCreditoPct = limite.compareTo(BigDecimal.ZERO) > 0
                ? Math.min(100, (int) Math.round(deudaActual.doubleValue() * 100.0 / limite.doubleValue()))
                : 0;

        LocalDateTime ultimaCompra = ventas.isEmpty() ? null : ventas.get(0).getFecha();
        Long diasDesdeUltima = ultimaCompra != null
                ? Math.max(0L, ChronoUnit.DAYS.between(ultimaCompra.toLocalDate(), LocalDate.now()))
                : null;

        Long frecuenciaDias = null;
        if (ventas.size() >= 2) {
            LocalDate masReciente = ventas.get(0).getFecha().toLocalDate();
            LocalDate masAntigua = ventas.get(ventas.size() - 1).getFecha().toLocalDate();
            long spanDias = Math.max(0L, ChronoUnit.DAYS.between(masAntigua, masReciente));
            frecuenciaDias = Math.max(1L, Math.round((double) spanDias / (ventas.size() - 1)));
        }

        String categoria;
        if (ventas.isEmpty()) {
            categoria = "NUEVO";
        } else if (totalComprado.compareTo(BigDecimal.valueOf(5000)) >= 0
                || totalPares >= 60
                || ventas.size() >= 8) {
            categoria = "VIP";
        } else if (ventas.size() >= 3
                || totalComprado.compareTo(BigDecimal.valueOf(1500)) >= 0
                || totalPares >= 20) {
            categoria = "FRECUENTE";
        } else {
            categoria = "REGULAR";
        }

        boolean sinCompraReciente = (diasDesdeUltima != null && diasDesdeUltima >= 30);
        boolean oportunidadRecompra = sinCompraReciente
                || (frecuenciaDias != null && diasDesdeUltima != null && diasDesdeUltima >= Math.max(7L, frecuenciaDias));

        return new ResumenClienteDto(
                cli,
                totalComprado,
                totalPagado,
                deudaActual,
                deudaVencida,
                creditoDisponible,
                usoCreditoPct,
                totalPares,
                ventas.size(),
                pedidos.size(),
                ultimaCompra,
                diasDesdeUltima,
                frecuenciaDias,
                categoria,
                sinCompraReciente,
                oportunidadRecompra
        );
    }

    private String construirRecomendacion(Cliente cli, ResumenClienteDto res,
                                          List<ItemPreferenciaDto> topModelos,
                                          List<ItemPreferenciaDto> topTallas) {
        if (res.deudaVencida().compareTo(BigDecimal.ZERO) > 0) {
            return "Prioridad de cobranza: mantiene S/ " + res.deudaVencida().setScale(2, RoundingMode.HALF_UP)
                    + " vencidos. Conviene regularizar abonos antes de ampliar su línea de crédito.";
        }
        if (res.oportunidadRecompra() && res.cantidadVentas() > 0) {
            String fav = !topModelos.isEmpty() ? " ofreciendo stock de " + topModelos.get(0).nombre() : "";
            String tallaFav = !topTallas.isEmpty() ? " (" + topTallas.get(0).nombre() + ")" : "";
            return "Oportunidad de recompra: han pasado " + res.diasDesdeUltimaCompra()
                    + " día(s) desde su última compra. Contáctalo por WhatsApp" + fav + tallaFav + ".";
        }
        if ("VIP".equals(res.categoria()) && res.usoCreditoPct() >= 80 && cli.getLimiteCredito().compareTo(BigDecimal.ZERO) > 0) {
            return "Cliente VIP con buen volumen de compra y línea de crédito casi al tope ("
                    + res.usoCreditoPct() + "%). Evalúa ampliar su límite si paga puntual.";
        }
        if ("NUEVO".equals(res.categoria())) {
            return "Cliente nuevo sin ventas facturadas todavía. Registra su primer pedido o venta para activar su historial de preferencias.";
        }
        String extra = !topModelos.isEmpty()
                ? " Su modelo favorito es " + topModelos.get(0).nombre() + "."
                : "";
        return "Cuenta saludable y al día en pagos." + extra;
    }

    @Transactional
    public void guardarCliente(Integer idCliente, String tipoDocumento, String numeroDocumento,
                               String nombreRazonSocial, String telefono, String correo,
                               String direccion, BigDecimal limiteCredito, Integer diasCredito) {
        String docLimpio = numeroDocumento.trim();
        BigDecimal limite = limiteCredito != null ? limiteCredito : BigDecimal.ZERO;
        int dias = diasCredito != null ? diasCredito : 0;

        if (limite.compareTo(BigDecimal.ZERO) < 0 || dias < 0) {
            throw new IllegalArgumentException("El límite y los días de crédito no pueden ser negativos.");
        }

        Optional<Cliente> existente = clienteRepo.findByNumeroDocumento(docLimpio);
        if (existente.isPresent() && !existente.get().getIdCliente().equals(idCliente)) {
            throw new IllegalArgumentException("Ya existe un cliente registrado con el documento " + docLimpio);
        }

        Cliente cliente = (idCliente != null)
                ? clienteRepo.findById(idCliente)
                    .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado."))
                : new Cliente();

        cliente.setTipoDocumento(tipoDocumento.trim().toUpperCase());
        cliente.setNumeroDocumento(docLimpio);
        cliente.setNombreRazonSocial(nombreRazonSocial.trim());
        cliente.setTelefono(telefono != null && !telefono.isBlank() ? telefono.trim() : null);
        cliente.setCorreo(correo != null && !correo.isBlank() ? correo.trim() : null);
        cliente.setDireccion(direccion != null && !direccion.isBlank() ? direccion.trim() : null);
        cliente.setLimiteCredito(limite);
        cliente.setDiasCredito(dias);

        clienteRepo.save(cliente);
    }

    @Transactional
    public void cambiarEstado(Integer idCliente) {
        Cliente cliente = clienteRepo.findById(idCliente)
                .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado."));
        cliente.setEstado(!Boolean.TRUE.equals(cliente.getEstado()));
        clienteRepo.save(cliente);
    }

    // DTOs del Perfil Comercial
    public record ResumenClienteDto(
            Cliente cliente,
            BigDecimal totalComprado,
            BigDecimal totalPagado,
            BigDecimal deudaActual,
            BigDecimal deudaVencida,
            BigDecimal creditoDisponible,
            int usoCreditoPct,
            int totalPares,
            int cantidadVentas,
            int cantidadPedidos,
            LocalDateTime ultimaCompra,
            Long diasDesdeUltimaCompra,
            Long frecuenciaDias,
            String categoria,
            boolean sinCompraReciente,
            boolean oportunidadRecompra
    ) {}

    public record ItemPreferenciaDto(
            String nombre,
            String extra,
            int pares,
            int porcentaje
    ) {}

    public record PerfilClienteDto(
            Cliente cliente,
            ResumenClienteDto resumen,
            BigDecimal ticketPromedio,
            BigDecimal promedioParesPorVenta,
            int ventasPagadas,
            int ventasPendientes,
            int ventasVencidas,
            List<ItemPreferenciaDto> topModelos,
            List<ItemPreferenciaDto> topTallas,
            List<ItemPreferenciaDto> topColores,
            List<Venta> ventas,
            List<Pedido> pedidos,
            List<PagoCliente> pagos,
            String recomendacionComercial
    ) {}
}