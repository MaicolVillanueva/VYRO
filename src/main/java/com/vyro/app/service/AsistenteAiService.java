package com.vyro.app.service;

import com.vyro.app.entity.InventarioMaterial;
import com.vyro.app.entity.InventarioProducto;
import com.vyro.app.entity.LoteProduccion;
import com.vyro.app.entity.Venta;
import com.vyro.app.repository.VentaRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;

@Service
public class AsistenteAiService {

    private final ReporteService reporteService;
    private final MetaVentaService metaService;
    private final MaterialService materialService;
    private final CatalogoService catalogoService;
    private final ProduccionService produccionService;
    private final PagoTrabajadorService pagoTrabajadorService;
    private final VentaRepository ventaRepo;

    public AsistenteAiService(ReporteService reporteService,
                              MetaVentaService metaService,
                              MaterialService materialService,
                              CatalogoService catalogoService,
                              ProduccionService produccionService,
                              PagoTrabajadorService pagoTrabajadorService,
                              VentaRepository ventaRepo) {
        this.reporteService = reporteService;
        this.metaService = metaService;
        this.materialService = materialService;
        this.catalogoService = catalogoService;
        this.produccionService = produccionService;
        this.pagoTrabajadorService = pagoTrabajadorService;
        this.ventaRepo = ventaRepo;
    }

    public RespuestaAi responder(String preguntaOriginal) {
        if (preguntaOriginal == null || preguntaOriginal.isBlank()) {
            return resumenGeneral();
        }

        String q = normalizar(preguntaOriginal);

        if (contieneAlguno(q, "deuda", "cobranza", "cobrar", "deben", "moroso", "credito", "vencid")) {
            return analizarCobranzas();
        }
        if (contieneAlguno(q, "material", "insumo", "suela", "cuero", "tela", "comprar", "almacen")) {
            return analizarMateriales();
        }
        if (contieneAlguno(q, "produccion", "lote", "taller", "etapa", "calidad", "fabric")) {
            return analizarProduccion();
        }
        if (contieneAlguno(q, "meta", "objetivo", "ritmo", "diari", "cumplir")) {
            return analizarMetas();
        }
        if (contieneAlguno(q, "trabajador", "personal", "planilla", "destajo", "pagar", "liquidacion", "adelanto")) {
            return analizarPersonal();
        }
        if (contieneAlguno(q, "stock", "zapatilla", "catalogo", "talla", "modelo", "vendido", "venta", "ingreso")) {
            return analizarVentasYStock();
        }
        if (contieneAlguno(q, "alerta", "riesgo", "problema", "urgente", "resumen", "como vamos", "estado")) {
            return resumenGeneral();
        }

        return new RespuestaAi(
                "No estoy seguro de qué indicador buscas, pero puedo ayudarte con tu taller al instante.\n\n"
                + "Prueba preguntarme:\n"
                + "• \"¿Quiénes me deben dinero?\"\n"
                + "• \"¿Qué materiales necesito comprar?\"\n"
                + "• \"¿Cómo va la producción y los lotes?\"\n"
                + "• \"¿Cómo voy con mi meta del mes?\"\n"
                + "• \"¿Cuánto debo pagar a los trabajadores?\"\n"
                + "• \"Dame un resumen general del taller\"",
                "/reportes",
                "Ver Reportes"
        );
    }

    private RespuestaAi resumenGeneral() {
        var res = reporteService.obtenerResumenEjecutivo();
        StringBuilder sb = new StringBuilder();
        sb.append("📊 Resumen actual de VYRO:\n\n");
        sb.append("• Ventas del mes: S/ ").append(fmt(res.ventasMes()))
          .append(" (").append(res.paresMes()).append(" pares vendidos)\n");
        sb.append("• Por cobrar a clientes: S/ ").append(fmt(res.totalPorCobrar())).append("\n");
        sb.append("• Por pagar a personal: S/ ").append(fmt(res.porPagarPersonal())).append("\n");
        sb.append("• Valor en almacén de insumos: S/ ").append(fmt(res.valorMateriales())).append("\n");
        sb.append("• Calidad aprobada: ").append(res.tasaCalidad()).append("%\n\n");

        if (res.alertas().isEmpty()) {
            sb.append("✅ No tienes alertas críticas en este momento.");
        } else {
            sb.append("⚠️ Tienes ").append(res.alertas().size()).append(" alerta(s) activa(s):\n");
            for (var al : res.alertas()) {
                sb.append("  - ").append(al.titulo()).append(": ").append(al.detalle()).append("\n");
            }
        }
        return new RespuestaAi(sb.toString(), "/reportes", "Abrir Reportes");
    }

    private RespuestaAi analizarCobranzas() {
        List<Venta> ventas = ventaRepo.findByEstadoOrderByFechaDesc("ACTIVA");
        LocalDate hoy = LocalDate.now();
        BigDecimal total = BigDecimal.ZERO;
        int pendientes = 0;
        int vencidas = 0;
        StringBuilder detalle = new StringBuilder();

        for (Venta v : ventas) {
            BigDecimal saldo = v.getSaldoPendiente();
            if (saldo.compareTo(BigDecimal.ZERO) > 0) {
                total = total.add(saldo);
                pendientes++;
                boolean venc = v.getFechaVencimiento() != null && v.getFechaVencimiento().isBefore(hoy);
                if (venc) vencidas++;
                if (pendientes <= 5) {
                    detalle.append("• ").append(v.getCliente().getNombreRazonSocial())
                           .append(" (").append(v.getCodigo()).append("): S/ ").append(fmt(saldo))
                           .append(venc ? " [VENCIDA]" : "").append("\n");
                }
            }
        }

        if (pendientes == 0) {
            return new RespuestaAi("✅ Excelente: no tienes cobranzas pendientes en este momento.", "/cobranzas", "Ver Cobranzas");
        }

        String texto = "💰 Estado de Cobranzas:\n\n"
                + "Tienes " + pendientes + " venta(s) con saldo pendiente por un total de S/ " + fmt(total)
                + (vencidas > 0 ? " (" + vencidas + " ya vencida(s)).\n\n" : ".\n\n")
                + "Principales cuentas por cobrar:\n" + detalle;
        return new RespuestaAi(texto, "/cobranzas", "Ir a Cobranzas");
    }

    private RespuestaAi analizarMateriales() {
        List<InventarioMaterial> criticos = materialService.listarInventario().stream()
                .filter(i -> Boolean.TRUE.equals(i.getMaterial().getEstado()))
                .filter(InventarioMaterial::isStockCritico)
                .toList();

        if (criticos.isEmpty()) {
            return new RespuestaAi(
                    "✅ Tu almacén de materia prima está abastecido: ningún material activo se encuentra por debajo del stock mínimo.",
                    "/materiales",
                    "Ver Materiales"
            );
        }

        StringBuilder sb = new StringBuilder();
        sb.append("⚠️ Materiales en stock crítico (").append(criticos.size()).append("):\n\n");
        for (InventarioMaterial inv : criticos) {
            sb.append("• ").append(inv.getMaterial().getNombre())
              .append(": quedan ").append(fmt(inv.getStockActual()))
              .append(" ").append(inv.getMaterial().getUnidad().getAbreviatura())
              .append(" (mínimo: ").append(fmt(inv.getStockMinimo())).append(")\n");
        }
        sb.append("\nSugerencia: genera una orden de compra para evitar frenar los próximos lotes.");
        return new RespuestaAi(sb.toString(), "/compras", "Ir a Compras");
    }

    private RespuestaAi analizarProduccion() {
        List<LoteProduccion> lotes = produccionService.listarLotes();
        List<LoteProduccion> enTaller = lotes.stream().filter(l -> "EN_PRODUCCION".equals(l.getEstado())).toList();
        List<LoteProduccion> enCalidad = lotes.stream().filter(l -> "CONTROL_CALIDAD".equals(l.getEstado())).toList();

        StringBuilder sb = new StringBuilder();
        sb.append("🏭 Estado de Producción:\n\n");
        sb.append("• Lotes en fabricación: ").append(enTaller.size()).append("\n");
        sb.append("• Lotes esperando Control de Calidad: ").append(enCalidad.size()).append("\n\n");

        if (!enTaller.isEmpty()) {
            sb.append("En proceso ahora:\n");
            enTaller.stream().limit(5).forEach(l ->
                    sb.append("• ").append(l.getCodigo()).append(" (")
                      .append(l.getCantidadProgramada()).append(" pares) — Etapa: ")
                      .append(l.getNombreEtapaActual()).append("\n")
            );
        }
        if (!enCalidad.isEmpty()) {
            sb.append("\nPendientes de inspección:\n");
            enCalidad.stream().limit(5).forEach(l ->
                    sb.append("• ").append(l.getCodigo()).append(" (")
                      .append(l.getCantidadProgramada()).append(" pares)\n")
            );
        }
        return new RespuestaAi(sb.toString(), "/produccion", "Ir a Producción");
    }

    private RespuestaAi analizarMetas() {
        LocalDate hoy = LocalDate.now();
        var m = metaService.obtenerResumenMes(hoy.getYear(), hoy.getMonthValue());
        if (!m.isTieneMeta()) {
            return new RespuestaAi(
                    "🎯 Aún no has configurado una meta comercial para este mes.\n\n"
                    + "Configúrala en el módulo Metas para que pueda calcular tu ritmo diario necesario.",
                    "/metas",
                    "Configurar Meta"
            );
        }

        String texto = "🎯 Avance de tu Meta del Mes:\n\n"
                + "• Pares: " + m.paresVendidos() + " / " + m.metaPares() + " (" + m.pctPares() + "%)\n"
                + "• Facturación: S/ " + fmt(m.ingresosVendidos()) + " / S/ " + fmt(m.metaIngresos()) + " (" + m.pctIngresos() + "%)\n"
                + "• Días operativos restantes: " + m.diasRestantes() + "\n\n"
                + "Ritmo diario necesario desde hoy:\n"
                + "👉 " + m.nuevaDiariaPares() + " pares/día (S/ " + fmt(m.nuevaDiariaIngresos()) + " por día).";
        return new RespuestaAi(texto, "/metas", "Ver Metas");
    }

    private RespuestaAi analizarPersonal() {
        BigDecimal porPagar = pagoTrabajadorService.totalPorPagarLiquidaciones(null);
        BigDecimal sinLiquidar = pagoTrabajadorService.totalSinLiquidar(null);
        BigDecimal adelantos = pagoTrabajadorService.totalAdelantosPendientes(null);

        String texto = "👷 Resumen de Pagos al Personal:\n\n"
                + "• Saldo pendiente en liquidaciones cerradas: S/ " + fmt(porPagar) + "\n"
                + "• Trabajo al destajo generado aún sin liquidar: S/ " + fmt(sinLiquidar) + "\n"
                + "• Adelantos / descuentos pendientes por aplicar: S/ " + fmt(adelantos);
        return new RespuestaAi(texto, "/pagos-trabajadores", "Ir a Destajo y Pagos");
    }

    private RespuestaAi analizarVentasYStock() {
        var res = reporteService.obtenerResumenEjecutivo();
        List<InventarioProducto> bajos = catalogoService.listarInventario().stream()
                .filter(i -> i.getStockActual() <= i.getStockMinimo())
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append("👟 Ventas y Stock de Zapatillas:\n\n");
        sb.append("• Ventas del mes: S/ ").append(fmt(res.ventasMes()))
          .append(" (").append(res.paresMes()).append(" pares)\n");

        if (!res.labelsModelos().isEmpty()) {
            sb.append("• Modelo más vendido: ").append(res.labelsModelos().get(0))
              .append(" (").append(res.paresModelos().get(0)).append(" pares)\n");
        }

        if (bajos.isEmpty()) {
            sb.append("\n✅ Todas tus variantes tienen stock por encima del mínimo.");
        } else {
            sb.append("\n⚠️ Variantes con stock bajo o agotado (").append(bajos.size()).append("):\n");
            bajos.stream().limit(5).forEach(inv ->
                    sb.append("• ").append(inv.getVariante().getModelo().getNombre())
                      .append(" T").append(inv.getVariante().getTalla().getNombre())
                      .append(" ").append(inv.getVariante().getColor().getNombre())
                      .append(": ").append(inv.getStockActual()).append(" pares\n")
            );
        }
        return new RespuestaAi(sb.toString(), "/catalogo", "Ver Catálogo y Stock");
    }

    private String normalizar(String texto) {
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.toLowerCase().trim();
    }

    private boolean contieneAlguno(String texto, String... palabras) {
        for (String p : palabras) {
            if (texto.contains(p)) return true;
        }
        return false;
    }

    private String fmt(BigDecimal n) {
        return n != null ? n.setScale(2, RoundingMode.HALF_UP).toPlainString() : "0.00";
    }

    public record RespuestaAi(String texto, String urlAccion, String textoAccion) {}
}