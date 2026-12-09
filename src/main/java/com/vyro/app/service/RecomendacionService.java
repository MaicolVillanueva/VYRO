package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.VentaRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class RecomendacionService {

    private final CatalogoService catalogoService;
    private final VentaRepository ventaRepo;
    private final PedidoService pedidoService;
    private final MaterialService materialService;
    private final FichaTecnicaService fichaService;
    private final CompraService compraService;
    private final ClienteService clienteService;

    public RecomendacionService(CatalogoService catalogoService,
                                VentaRepository ventaRepo,
                                PedidoService pedidoService,
                                MaterialService materialService,
                                FichaTecnicaService fichaService,
                                CompraService compraService,
                                ClienteService clienteService) {
        this.catalogoService = catalogoService;
        this.ventaRepo = ventaRepo;
        this.pedidoService = pedidoService;
        this.materialService = materialService;
        this.fichaService = fichaService;
        this.compraService = compraService;
        this.clienteService = clienteService;
    }

    public PanelRecomendacionesDto generarPanel() {
        List<InventarioProducto> inventarios = catalogoService.listarInventario();
        List<Venta> ventasActivas = ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");
        List<Pedido> pedidos = pedidoService.listarPedidos();
        List<FichaTecnica> fichasActivas = fichaService.listarActivas();

        Map<Integer, FichaTecnica> fichaPorModelo = new HashMap<>();
        for (FichaTecnica ft : fichasActivas) {
            fichaPorModelo.putIfAbsent(ft.getModelo().getIdModelo(), ft);
        }

        // 1. Ventas de los últimos 30 días por variante
        LocalDate hace30Dias = LocalDate.now().minusDays(30);
        Map<Integer, Integer> vendidos30d = new HashMap<>();
        for (Venta v : ventasActivas) {
            if (!v.getFecha().toLocalDate().isBefore(hace30Dias)) {
                for (DetalleVenta dv : v.getDetalles()) {
                    vendidos30d.merge(dv.getVariante().getIdVariante(), dv.getCantidad(), Integer::sum);
                }
            }
        }

        // 2. Pares comprometidos en pedidos activos (no entregados ni cancelados)
        Map<Integer, Integer> pedidosActivosPorVar = new HashMap<>();
        for (Pedido p : pedidos) {
            if (!"ENTREGADO".equals(p.getEstado()) && !"CANCELADO".equals(p.getEstado())) {
                for (DetallePedido dp : p.getDetalles()) {
                    pedidosActivosPorVar.merge(dp.getVariante().getIdVariante(), dp.getCantidad(), Integer::sum);
                }
            }
        }

        // === BLOQUE A: QUÉ FABRICAR ===
        List<RecProduccionDto> recProduccion = new ArrayList<>();
        Map<Integer, Integer> paresSugeridosPorModelo = new HashMap<>();

        for (InventarioProducto inv : inventarios) {
            ProductoVariante pv = inv.getVariante();
            int idVar = pv.getIdVariante();
            int stock = inv.getStockActual() != null ? inv.getStockActual() : 0;
            int minimo = inv.getStockMinimo() != null ? inv.getStockMinimo() : 0;
            int v30 = vendidos30d.getOrDefault(idVar, 0);
            int ped = pedidosActivosPorVar.getOrDefault(idVar, 0);

            // Objetivo sugerido: cubrir pedidos activos + demanda estimada de 15 días + colchón mínimo
            int demandaQuincenal = (int) Math.ceil(v30 / 2.0);
            int stockObjetivo = Math.max(minimo * 2, ped + demandaQuincenal);
            int sugerido = stockObjetivo - stock;

            if (sugerido > 0 && (stock <= minimo || ped > stock || v30 > 0)) {
                // Redondear hacia arriba a múltiplos de 6 si es >= 6 para facilitar lotes de taller
                int paresLote = sugerido >= 6 ? ((sugerido + 5) / 6) * 6 : sugerido;

                String prioridad;
                String motivo;
                if (ped > stock) {
                    prioridad = "URGENTE";
                    motivo = "Pedidos activos (" + ped + " pares) superan tu stock actual (" + stock + ").";
                } else if (stock == 0 && v30 > 0) {
                    prioridad = "URGENTE";
                    motivo = "Agotado con " + v30 + " pares vendidos en los últimos 30 días.";
                } else if (stock <= minimo) {
                    prioridad = "ALTA";
                    motivo = "Stock por debajo del mínimo (" + minimo + " pares)"
                            + (v30 > 0 ? " y rotación de " + v30 + " pares/mes." : ".");
                } else {
                    prioridad = "MEDIA";
                    motivo = "Alta rotación (" + v30 + " pares/mes): conviene reponer antes de agotarse.";
                }

                boolean tieneReceta = fichaPorModelo.containsKey(pv.getModelo().getIdModelo());
                recProduccion.add(new RecProduccionDto(
                        pv, stock, minimo, v30, ped, paresLote, prioridad, motivo, tieneReceta
                ));

                if (tieneReceta) {
                    paresSugeridosPorModelo.merge(pv.getModelo().getIdModelo(), paresLote, Integer::sum);
                }
            }
        }

        recProduccion.sort(Comparator
                .comparingInt((RecProduccionDto r) -> pesoPrioridad(r.prioridad()))
                .thenComparing(RecProduccionDto::paresSugeridos, Comparator.reverseOrder()));

        // === BLOQUE B: QUÉ MATERIALES COMPRAR ===
        // 1) Consumo necesario para fabricar las recomendaciones de producción (según Costeo por Par)
        Map<Integer, BigDecimal> demandaProduccionPorMat = new HashMap<>();
        for (Map.Entry<Integer, Integer> entry : paresSugeridosPorModelo.entrySet()) {
            FichaTecnica ft = fichaPorModelo.get(entry.getKey());
            if (ft == null) continue;
            BigDecimal pares = BigDecimal.valueOf(entry.getValue());
            for (DetalleFichaTecnica det : ft.getDetalles()) {
                BigDecimal req = det.getCantidadPorPar().multiply(pares);
                demandaProduccionPorMat.merge(det.getMaterial().getIdMaterial(), req, BigDecimal::add);
            }
        }

        // 2) Material que ya viene en camino en Órdenes de Compra abiertas
        Map<Integer, BigDecimal> enCaminoPorMat = new HashMap<>();
        for (OrdenCompra oc : compraService.listarOrdenes()) {
            if (!oc.isPuedeRecibir()) continue;
            for (DetalleOrdenCompra d : oc.getDetalles()) {
                BigDecimal pend = d.getCantidadPendiente();
                if (pend.compareTo(BigDecimal.ZERO) > 0) {
                    enCaminoPorMat.merge(d.getMaterial().getIdMaterial(), pend, BigDecimal::add);
                }
            }
        }

        List<RecCompraDto> recCompras = new ArrayList<>();
        for (InventarioMaterial invMat : materialService.listarInventario()) {
            Material mat = invMat.getMaterial();
            if (!Boolean.TRUE.equals(mat.getEstado())) continue;

            BigDecimal stock = invMat.getStockActual();
            BigDecimal minimo = invMat.getStockMinimo();
            BigDecimal enCamino = enCaminoPorMat.getOrDefault(mat.getIdMaterial(), BigDecimal.ZERO);
            BigDecimal demandaProd = demandaProduccionPorMat.getOrDefault(mat.getIdMaterial(), BigDecimal.ZERO);

            BigDecimal disponibleProyectado = stock.add(enCamino);
            BigDecimal requeridoTotal = minimo.add(demandaProd);
            BigDecimal faltante = requeridoTotal.subtract(disponibleProyectado);

            if (faltante.compareTo(BigDecimal.ZERO) > 0 || invMat.isStockCritico()) {
                BigDecimal comprarSug = faltante.compareTo(BigDecimal.ZERO) > 0
                        ? faltante.setScale(2, RoundingMode.CEILING)
                        : minimo.multiply(BigDecimal.valueOf(1.5)).subtract(disponibleProyectado)
                                .max(BigDecimal.ONE).setScale(2, RoundingMode.CEILING);

                BigDecimal costoEst = comprarSug.multiply(
                        mat.getCostoPromedio() != null ? mat.getCostoPromedio() : BigDecimal.ZERO
                ).setScale(2, RoundingMode.HALF_UP);

                String prioridad;
                String motivo;
                if (stock.compareTo(BigDecimal.ZERO) <= 0) {
                    prioridad = "URGENTE";
                    motivo = "Material agotado en almacén.";
                } else if (invMat.isStockCritico() && demandaProd.compareTo(BigDecimal.ZERO) > 0) {
                    prioridad = "URGENTE";
                    motivo = "Por debajo del mínimo y necesario para reponer producción sugerida.";
                } else if (invMat.isStockCritico()) {
                    prioridad = "ALTA";
                    motivo = "Stock en o por debajo del mínimo configurado.";
                } else {
                    prioridad = "MEDIA";
                    motivo = "Stock actual insuficiente para cubrir la producción recomendada.";
                }

                recCompras.add(new RecCompraDto(
                        mat, stock, minimo, enCamino, demandaProd.setScale(2, RoundingMode.HALF_UP),
                        comprarSug, costoEst, prioridad, motivo
                ));
            }
        }

        recCompras.sort(Comparator
                .comparingInt((RecCompraDto r) -> pesoPrioridad(r.prioridad()))
                .thenComparing(RecCompraDto::costoEstimado, Comparator.reverseOrder()));

        // === BLOQUE C: PRIORIDAD DE COBRANZAS ===
        Map<Integer, ClienteService.ResumenClienteDto> resumenesClientes = clienteService.mapearResumenesComerciales();
        List<RecCobranzaDto> recCobranzas = new ArrayList<>();

        Map<Integer, Long> maxAtrasoPorCliente = new HashMap<>();
        Map<Integer, Integer> ventasConSaldoPorCliente = new HashMap<>();
        BigDecimal totalPorCobrar = BigDecimal.ZERO;

        for (Venta v : ventasActivas) {
            BigDecimal saldo = v.getSaldoPendiente();
            if (saldo.compareTo(BigDecimal.ZERO) > 0) {
                totalPorCobrar = totalPorCobrar.add(saldo);
                Integer idCli = v.getCliente().getIdCliente();
                ventasConSaldoPorCliente.merge(idCli, 1, Integer::sum);
                maxAtrasoPorCliente.merge(idCli, v.getDiasAtraso(), Math::max);
            }
        }

        for (ClienteService.ResumenClienteDto res : resumenesClientes.values()) {
            if (res.deudaActual().compareTo(BigDecimal.ZERO) <= 0) continue;

            Integer idCli = res.cliente().getIdCliente();
            long maxAtraso = maxAtrasoPorCliente.getOrDefault(idCli, 0L);
            int cantVentas = ventasConSaldoPorCliente.getOrDefault(idCli, 0);
            int concentracionPct = totalPorCobrar.compareTo(BigDecimal.ZERO) > 0
                    ? (int) Math.round(res.deudaActual().doubleValue() * 100.0 / totalPorCobrar.doubleValue())
                    : 0;

            String prioridad;
            String accionSugerida;
            if (maxAtraso >= 15 || res.deudaVencida().compareTo(BigDecimal.valueOf(1000)) >= 0) {
                prioridad = "URGENTE";
                accionSugerida = "Llamar hoy y pausar nuevo crédito hasta recibir abono (" + maxAtraso + " días de atraso).";
            } else if (res.deudaVencida().compareTo(BigDecimal.ZERO) > 0) {
                prioridad = "ALTA";
                accionSugerida = "Enviar recordatorio de pago por WhatsApp (" + maxAtraso + " día(s) vencidos).";
            } else if (res.usoCreditoPct() >= 80) {
                prioridad = "MEDIA";
                accionSugerida = "Línea de crédito al " + res.usoCreditoPct() + "%. Confirmar fecha de próximo abono.";
            } else {
                prioridad = "SEGUIMIENTO";
                accionSugerida = "Saldo vigente dentro del plazo pactado.";
            }

            recCobranzas.add(new RecCobranzaDto(
                    res.cliente(), res.deudaActual(), res.deudaVencida(),
                    maxAtraso, cantVentas, concentracionPct, prioridad, accionSugerida
            ));
        }

        recCobranzas.sort(Comparator
                .comparingInt((RecCobranzaDto r) -> pesoPrioridad(r.prioridad()))
                .thenComparing(RecCobranzaDto::deudaVencida, Comparator.reverseOrder())
                .thenComparing(RecCobranzaDto::deudaTotal, Comparator.reverseOrder()));

        // === BLOQUE D: OPORTUNIDADES DE RECOMPRA ===
        // Modelo más comprado por cada cliente para sugerir qué ofrecerle
        Map<Integer, Map<String, Integer>> modelosPorCliente = new HashMap<>();
        for (Venta v : ventasActivas) {
            Integer idCli = v.getCliente().getIdCliente();
            Map<String, Integer> mapMod = modelosPorCliente.computeIfAbsent(idCli, k -> new HashMap<>());
            for (DetalleVenta dv : v.getDetalles()) {
                mapMod.merge(dv.getVariante().getModelo().getNombre(), dv.getCantidad(), Integer::sum);
            }
        }

        List<RecRecompraDto> recRecompras = new ArrayList<>();
        for (ClienteService.ResumenClienteDto res : resumenesClientes.values()) {
            if (!Boolean.TRUE.equals(res.cliente().getEstado())) continue;
            if (res.cantidadVentas() == 0 || !res.oportunidadRecompra()) continue;

            String modeloFav = modelosPorCliente.getOrDefault(res.cliente().getIdCliente(), Map.of())
                    .entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse("tus modelos nuevos");

            String mensajeSug = "Lleva " + res.diasDesdeUltimaCompra() + " día(s) sin comprar"
                    + (res.frecuenciaDias() != null ? " (suele pedir cada " + res.frecuenciaDias() + " días)." : ".")
                    + " Ofrécele stock disponible de " + modeloFav + ".";

            recRecompras.add(new RecRecompraDto(
                    res.cliente(),
                    res.categoria(),
                    res.totalComprado(),
                    res.totalPares(),
                    res.diasDesdeUltimaCompra() != null ? res.diasDesdeUltimaCompra() : 0L,
                    res.frecuenciaDias(),
                    modeloFav,
                    mensajeSug
            ));
        }

        recRecompras.sort(Comparator
                .comparing(RecRecompraDto::totalComprado, Comparator.reverseOrder())
                .thenComparing(RecRecompraDto::diasSinComprar, Comparator.reverseOrder()));

        BigDecimal inversionComprasSug = recCompras.stream()
                .map(RecCompraDto::costoEstimado)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int totalParesFabricarSug = recProduccion.stream()
                .mapToInt(RecProduccionDto::paresSugeridos)
                .sum();

        return new PanelRecomendacionesDto(
                recProduccion,
                recCompras,
                recCobranzas,
                recRecompras,
                totalParesFabricarSug,
                inversionComprasSug,
                totalPorCobrar
        );
    }

    private int pesoPrioridad(String prioridad) {
        return switch (prioridad) {
            case "URGENTE" -> 1;
            case "ALTA" -> 2;
            case "MEDIA" -> 3;
            default -> 4;
        };
    }

    public record RecProduccionDto(
            ProductoVariante variante,
            int stockActual,
            int stockMinimo,
            int vendidos30Dias,
            int paresEnPedidos,
            int paresSugeridos,
            String prioridad,
            String motivo,
            boolean tieneReceta
    ) {
        public boolean isTieneReceta() { return tieneReceta; }
    }

    public record RecCompraDto(
            Material material,
            BigDecimal stockActual,
            BigDecimal stockMinimo,
            BigDecimal enCamino,
            BigDecimal demandaProduccion,
            BigDecimal cantidadSugerida,
            BigDecimal costoEstimado,
            String prioridad,
            String motivo
    ) {}

    public record RecCobranzaDto(
            Cliente cliente,
            BigDecimal deudaTotal,
            BigDecimal deudaVencida,
            long maxDiasAtraso,
            int ventasConSaldo,
            int concentracionPct,
            String prioridad,
            String accionSugerida
    ) {}

    public record RecRecompraDto(
            Cliente cliente,
            String categoria,
            BigDecimal totalComprado,
            int totalPares,
            long diasSinComprar,
            Long frecuenciaDias,
            String modeloFavorito,
            String mensajeSugerido
    ) {}

    public record PanelRecomendacionesDto(
            List<RecProduccionDto> produccion,
            List<RecCompraDto> compras,
            List<RecCobranzaDto> cobranzas,
            List<RecRecompraDto> recompras,
            int totalParesFabricar,
            BigDecimal inversionComprasEstimada,
            BigDecimal totalCarteraPorCobrar
    ) {}
}