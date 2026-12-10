package com.vyro.app.service;

import com.vyro.app.entity.*;
import com.vyro.app.repository.VentaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ReporteService {

    private static final DateTimeFormatter FMT_DIA = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter FMT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final VentaRepository ventaRepo;
    private final CatalogoService catalogoService;
    private final MaterialService materialService;
    private final ProduccionService produccionService;
    private final PagoTrabajadorService pagoTrabajadorService;

    public ReporteService(VentaRepository ventaRepo,
                          CatalogoService catalogoService,
                          MaterialService materialService,
                          ProduccionService produccionService,
                          PagoTrabajadorService pagoTrabajadorService) {
        this.ventaRepo = ventaRepo;
        this.catalogoService = catalogoService;
        this.materialService = materialService;
        this.produccionService = produccionService;
        this.pagoTrabajadorService = pagoTrabajadorService;
    }

    @Transactional(readOnly = true)
    public ResumenEjecutivo obtenerResumenEjecutivo() {
        List<Venta> ventas = ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");
        LocalDate hoy = LocalDate.now();
        YearMonth mesActual = YearMonth.from(hoy);

        BigDecimal ventasMes = BigDecimal.ZERO;
        int paresMes = 0;
        BigDecimal totalPorCobrar = BigDecimal.ZERO;
        int cobranzasVencidas = 0;

        // 1. Ventas de los últimos 7 días
        Map<LocalDate, BigDecimal> mapaDias = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) {
            mapaDias.put(hoy.minusDays(i), BigDecimal.ZERO);
        }

        // 2. Top modelos vendidos
        Map<String, Integer> mapaModelos = new HashMap<>();

        for (Venta v : ventas) {
            LocalDate fv = v.getFecha().toLocalDate();
            if (YearMonth.from(fv).equals(mesActual)) {
                ventasMes = ventasMes.add(v.getTotal());
                for (DetalleVenta d : v.getDetalles()) {
                    paresMes += d.getCantidad();
                }
            }
            if (mapaDias.containsKey(fv)) {
                mapaDias.put(fv, mapaDias.get(fv).add(v.getTotal()));
            }
            for (DetalleVenta d : v.getDetalles()) {
                String nombreModelo = d.getVariante().getModelo().getNombre();
                mapaModelos.merge(nombreModelo, d.getCantidad(), Integer::sum);
            }

            BigDecimal saldo = v.getSaldoPendiente();
            if (saldo.compareTo(BigDecimal.ZERO) > 0) {
                totalPorCobrar = totalPorCobrar.add(saldo);
                if (v.getFechaVencimiento() != null && v.getFechaVencimiento().isBefore(hoy)) {
                    cobranzasVencidas++;
                }
            }
        }

        List<String> labelsDias = mapaDias.keySet().stream().map(d -> d.format(FMT_DIA)).toList();
        List<BigDecimal> montosDias = new ArrayList<>(mapaDias.values());

       var topModelos = mapaModelos.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5)
                .toList();
        List<String> labelsModelos = topModelos.stream().map(Map.Entry::getKey).toList();
        List<Integer> paresModelos = topModelos.stream().map(Map.Entry::getValue).toList();

        // 3. Valor de inventario de materia prima y alertas
        List<InventarioMaterial> invMat = materialService.listarInventario().stream()
                .filter(i -> Boolean.TRUE.equals(i.getMaterial().getEstado()))
                .toList();
        BigDecimal valorMateriales = invMat.stream()
                .map(InventarioMaterial::getValorStock)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal porPagarPersonal = pagoTrabajadorService.totalPorPagarLiquidaciones(null);

        // 4. Calidad
        List<ControlCalidad> controles = produccionService.listarControles();
        int rev = controles.stream().mapToInt(ControlCalidad::getCantidadRevisada).sum();
        int aprob = controles.stream().mapToInt(ControlCalidad::getCantidadAprobada).sum();
        BigDecimal tasaCalidad = rev > 0
                ? BigDecimal.valueOf(aprob * 100.0).divide(BigDecimal.valueOf(rev), 1, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(100);

        // 5. Centro de Alertas
        List<AlertaDto> alertas = new ArrayList<>();

        if (cobranzasVencidas > 0) {
            alertas.add(new AlertaDto("danger", "bi-exclamation-octagon",
                    "Cobranzas vencidas",
                    "Tienes " + cobranzasVencidas + " venta(s) a crédito vencidas. Saldo total por cobrar: S/ " + totalPorCobrar.setScale(2, RoundingMode.HALF_UP),
                    "/cobranzas", "Ver Cobranzas"));
        }

        long matCriticos = invMat.stream().filter(InventarioMaterial::isStockCritico).count();
        if (matCriticos > 0) {
            alertas.add(new AlertaDto("danger", "bi-layers",
                    "Materia prima en stock crítico",
                    matCriticos + " insumo(s) están en o por debajo del stock mínimo. Conviene generar una orden de compra.",
                    "/materiales", "Ver Materiales"));
        }

        long prodCriticos = catalogoService.listarInventario().stream()
                .filter(i -> i.getStockActual() <= i.getStockMinimo())
                .count();
        if (prodCriticos > 0) {
            alertas.add(new AlertaDto("warning", "bi-box-seam",
                    "Zapatillas con stock bajo",
                    prodCriticos + " variante(s) de producto terminado tienen stock bajo o agotado.",
                    "/catalogo", "Ver Catálogo"));
        }

        int lotesCalidad = produccionService.listarLotesEnCalidad().size();
        if (lotesCalidad > 0) {
            alertas.add(new AlertaDto("warning", "bi-patch-check",
                    "Lotes esperando Control de Calidad",
                    lotesCalidad + " lote(s) terminaron acabado y esperan inspección para ingresar al stock de venta.",
                    "/produccion?tab=calidad", "Ir a Calidad"));
        }

        if (porPagarPersonal.compareTo(BigDecimal.ZERO) > 0) {
            alertas.add(new AlertaDto("info", "bi-cash-stack",
                    "Liquidaciones de personal pendientes",
                    "Hay S/ " + porPagarPersonal.setScale(2, RoundingMode.HALF_UP) + " pendientes de pago en liquidaciones de trabajadores.",
                    "/pagos-trabajadores", "Ver Pagos"));
        }

        return new ResumenEjecutivo(
                ventasMes, paresMes, totalPorCobrar, porPagarPersonal,
                valorMateriales, tasaCalidad,
                labelsDias, montosDias, labelsModelos, paresModelos, alertas
        );
    }

    @Transactional(readOnly = true)
    public String generarCsvVentas() {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Codigo;Fecha;Cliente;Tipo;Total;Saldo Pendiente;Estado Pago\n");
        for (Venta v : ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA")) {
            sb.append(csv(v.getCodigo())).append(';')
              .append(csv(v.getFecha().format(FMT_FECHA))).append(';')
              .append(csv(v.getCliente().getNombreRazonSocial())).append(';')
              .append(csv(v.getTipoVenta())).append(';')
              .append(v.getTotal()).append(';')
              .append(v.getSaldoPendiente()).append(';')
              .append(csv(v.getEstadoPago())).append('\n');
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String generarCsvCobranzas() {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Codigo Venta;Cliente;Fecha Venta;Vencimiento;Total;Saldo Pendiente\n");
        for (Venta v : ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA")) {
            if (v.getSaldoPendiente().compareTo(BigDecimal.ZERO) > 0) {
                sb.append(csv(v.getCodigo())).append(';')
                  .append(csv(v.getCliente().getNombreRazonSocial())).append(';')
                  .append(csv(v.getFecha().format(FMT_FECHA))).append(';')
                  .append(v.getFechaVencimiento() != null ? v.getFechaVencimiento() : "-").append(';')
                  .append(v.getTotal()).append(';')
                  .append(v.getSaldoPendiente()).append('\n');
            }
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String generarCsvMateriales() {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Codigo;Material;Unidad;Costo Promedio;Stock Actual;Stock Minimo;Valor Stock;Estado\n");
        for (InventarioMaterial inv : materialService.listarInventario()) {
            Material m = inv.getMaterial();
            sb.append(csv(m.getCodigo())).append(';')
              .append(csv(m.getNombre())).append(';')
              .append(csv(m.getUnidad().getAbreviatura())).append(';')
              .append(m.getCostoPromedio()).append(';')
              .append(inv.getStockActual()).append(';')
              .append(inv.getStockMinimo()).append(';')
              .append(inv.getValorStock().setScale(2, RoundingMode.HALF_UP)).append(';')
              .append(inv.isStockCritico() ? "STOCK BAJO" : "OK").append('\n');
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String generarCsvProduccion() {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Lote;Orden;Zapatilla;Programados;Aprobados;Etapa Actual;Estado\n");
        for (LoteProduccion l : produccionService.listarLotes()) {
            String zap = l.getDetalleOp().getVariante().getModelo().getNombre()
                    + " T" + l.getDetalleOp().getVariante().getTalla().getNombre()
                    + " " + l.getDetalleOp().getVariante().getColor().getNombre();
            sb.append(csv(l.getCodigo())).append(';')
              .append(csv(l.getDetalleOp().getOrdenProduccion().getCodigo())).append(';')
              .append(csv(zap)).append(';')
              .append(l.getCantidadProgramada()).append(';')
              .append(l.getCantidadTerminada()).append(';')
              .append(csv(l.getNombreEtapaActual())).append(';')
              .append(csv(l.getEstado())).append('\n');
        }
        return sb.toString();
    }

    private String csv(String valor) {
        if (valor == null) return "";
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }

    public record AlertaDto(String nivel, String icono, String titulo, String detalle, String url, String textoBoton) {}

    public record ResumenEjecutivo(
            BigDecimal ventasMes,
            int paresMes,
            BigDecimal totalPorCobrar,
            BigDecimal porPagarPersonal,
            BigDecimal valorMateriales,
            BigDecimal tasaCalidad,
            List<String> labelsDias,
            List<BigDecimal> montosDias,
            List<String> labelsModelos,
            List<Integer> paresModelos,
            List<AlertaDto> alertas
    ) {}
}