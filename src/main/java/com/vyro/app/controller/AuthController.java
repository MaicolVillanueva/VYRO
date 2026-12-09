package com.vyro.app.controller;

import com.vyro.app.entity.InventarioProducto;
import com.vyro.app.entity.LoteProduccion;
import com.vyro.app.entity.Pedido;
import com.vyro.app.service.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.util.List;

@Controller
public class AuthController {

    private final CatalogoService catalogoService;
    private final PedidoService pedidoService;
    private final VentaService ventaService;
    private final ProduccionService produccionService;
    private final MetaVentaService metaService;
    private final ReporteService reporteService;

    public AuthController(CatalogoService catalogoService,
                          PedidoService pedidoService,
                          VentaService ventaService,
                          ProduccionService produccionService,
                          MetaVentaService metaService,
                          ReporteService reporteService) {
        this.catalogoService = catalogoService;
        this.pedidoService = pedidoService;
        this.ventaService = ventaService;
        this.produccionService = produccionService;
        this.metaService = metaService;
        this.reporteService = reporteService;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping({"/", "/dashboard"})
    public String dashboard(Model model) {
        List<InventarioProducto> inventarios = catalogoService.listarInventario();
        int paresEnStock = inventarios.stream().mapToInt(InventarioProducto::getStockActual).sum();
        long alertasStockBajo = inventarios.stream()
                .filter(i -> i.getStockActual() <= i.getStockMinimo()).count();

        List<Pedido> pedidosActivos = pedidoService.listarPedidos().stream()
                .filter(p -> !"ENTREGADO".equals(p.getEstado()) && !"CANCELADO".equals(p.getEstado()))
                .toList();

        List<LoteProduccion> lotes = produccionService.listarLotes();
        long lotesEnTaller = lotes.stream().filter(l -> "EN_PRODUCCION".equals(l.getEstado())).count();
        int lotesEnCalidad = produccionService.listarLotesEnCalidad().size();

        LocalDate hoy = LocalDate.now();
        var resumenEjecutivo = reporteService.obtenerResumenEjecutivo();
        var metaMes = metaService.obtenerResumenMes(hoy.getYear(), hoy.getMonthValue());

        model.addAttribute("resumen", resumenEjecutivo);
        model.addAttribute("metaMes", metaMes);
        model.addAttribute("paresEnStock", paresEnStock);
        model.addAttribute("alertasStockBajo", alertasStockBajo);
        model.addAttribute("ventasConSaldo", ventaService.listarVentasConSaldo().size());
        model.addAttribute("lotesEnTaller", lotesEnTaller);
        model.addAttribute("lotesEnCalidad", lotesEnCalidad);
        model.addAttribute("totalPedidosActivos", pedidosActivos.size());
        model.addAttribute("ultimosPedidos", pedidosActivos.stream().limit(5).toList());
        return "dashboard";
    }
}