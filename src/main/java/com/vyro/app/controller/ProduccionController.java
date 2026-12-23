package com.vyro.app.controller;

import com.vyro.app.entity.*;
import com.vyro.app.service.CatalogoService;
import com.vyro.app.service.ProduccionService;
import com.vyro.app.service.ReservaService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/produccion")
public class ProduccionController {

    private final ProduccionService produccionService;
    private final CatalogoService catalogoService;
    private final ReservaService reservaService;
    private final com.vyro.app.service.ReservaStockOutboxProcessor reservaStockOutboxProcessor;

    public ProduccionController(ProduccionService produccionService,
                                CatalogoService catalogoService,
                                ReservaService reservaService,
                                com.vyro.app.service.ReservaStockOutboxProcessor reservaStockOutboxProcessor) {
        this.produccionService = produccionService;
        this.catalogoService = catalogoService;
        this.reservaService = reservaService;
        this.reservaStockOutboxProcessor = reservaStockOutboxProcessor;
    }

    @GetMapping
    public String verProduccion(@RequestParam(defaultValue = "ordenes") String tab, Model model) {
        List<OrdenProduccion> ordenes = produccionService.listarOrdenes();
        List<LoteProduccion> lotes = produccionService.listarLotes();
        List<LoteProduccion> lotesCalidad = produccionService.listarLotesEnCalidad();
        List<ControlCalidad> controles = produccionService.listarControles();

        // Capacidad actual por línea de orden de producción
        Map<Integer, Integer> maxProducible = new HashMap<>();
        Map<Integer, String> materialLimitante = new HashMap<>();
        for (OrdenProduccion op : ordenes) {
            for (DetalleOrdenProduccion det : op.getDetalles()) {
                ProduccionService.CapacidadProduccion cap = produccionService.calcularCapacidadActual(det);
                maxProducible.put(det.getIdDetalleOp(), cap.maxPares());
                if (cap.materialLimitante() != null) {
                    materialLimitante.put(det.getIdDetalleOp(), cap.materialLimitante());
                }
            }
        }

        // KPIs
        long ordenesActivas = ordenes.stream()
                .filter(o -> !"COMPLETADA".equals(o.getEstado()) && !"CANCELADA".equals(o.getEstado()))
                .count();
        long lotesEnProceso = lotes.stream()
                .filter(l -> "EN_PRODUCCION".equals(l.getEstado()))
                .count();

        int totalRevisados = controles.stream().mapToInt(ControlCalidad::getCantidadRevisada).sum();
        int totalAprobados = controles.stream().mapToInt(ControlCalidad::getCantidadAprobada).sum();
        BigDecimal tasaAprobacion = totalRevisados > 0
                ? BigDecimal.valueOf(totalAprobados * 100.0).divide(BigDecimal.valueOf(totalRevisados), 1, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(100);

        List<ReservaService.PedidoAtencion> pedidosAtencion = reservaService.listarPedidosPorAtender();
        long pedidosPendientes = pedidosAtencion.stream()
                .filter(p -> !ReservaService.ATENCION_LISTO.equals(p.estadoAtencion()))
                .count();

        model.addAttribute("tabActiva", tab);
        model.addAttribute("ordenes", ordenes);
        model.addAttribute("lotes", lotes);
        model.addAttribute("lotesCalidad", lotesCalidad);
        model.addAttribute("controles", controles);
        model.addAttribute("tiposDefecto", produccionService.listarTiposDefecto());
        model.addAttribute("etapas", produccionService.listarEtapas());
        model.addAttribute("pedidosAtencion", pedidosAtencion);
        model.addAttribute("pedidosPendientes", pedidosPendientes);
        model.addAttribute("inventarios", catalogoService.listarInventario());
        model.addAttribute("maxProducible", maxProducible);
        model.addAttribute("materialLimitante", materialLimitante);

        model.addAttribute("ordenesActivas", ordenesActivas);
        model.addAttribute("lotesEnProceso", lotesEnProceso);
        model.addAttribute("lotesEnCalidad", lotesCalidad.size());
        model.addAttribute("tasaAprobacion", tasaAprobacion);
        return "produccion";
    }

    @PostMapping("/ordenes/manual")
    public String crearOrdenManual(@RequestParam Integer idVariante,
                                   @RequestParam Integer cantidad,
                                   @RequestParam(required = false) String observacion,
                                   Authentication auth,
                                   RedirectAttributes ra) {
        try {
            produccionService.crearOrdenManual(idVariante, cantidad, observacion, auth.getName());
            ra.addFlashAttribute("exito", "Orden de producción creada y materiales validados.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/produccion?tab=ordenes";
    }

    @PostMapping("/ordenes/desde-pedido")
    public String crearOrdenDesdePedido(@RequestParam Integer idPedido,
                                        @RequestParam(required = false) String observacion,
                                        Authentication auth,
                                        RedirectAttributes ra) {
        try {
            produccionService.crearOrdenDesdePedido(idPedido, observacion, auth.getName());
            ra.addFlashAttribute("exito", "Orden de producción generada desde el pedido.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/produccion?tab=ordenes";
    }

    @PostMapping("/pedidos/renovar-reservas")
    public String renovarReservas(RedirectAttributes ra) {
        int reservados = reservaStockOutboxProcessor.renovarTodosPendientesManual();
        ra.addFlashAttribute("exito",
                "Reservas actualizadas con el stock actual: " + reservados + " pares reservados.");
        return "redirect:/produccion?tab=pedidos";
    }

    @PostMapping("/detalles/{id}/recalcular")
    public String recalcular(@PathVariable Integer id, RedirectAttributes ra) {
        try {
            produccionService.recalcularRequerimientos(id);
            ra.addFlashAttribute("exito", "Disponibilidad de materiales actualizada con el stock actual.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/produccion?tab=ordenes";
    }

    @PostMapping("/lotes/crear")
    public String crearLote(@RequestParam Integer idDetalleOp,
                            @RequestParam Integer cantidadLote,
                            @RequestParam(required = false) String observacion,
                            Authentication auth,
                            RedirectAttributes ra) {
        try {
            produccionService.crearLoteParcial(idDetalleOp, cantidadLote, observacion, auth.getName());
            ra.addFlashAttribute("exito", "Lote iniciado en etapa CORTE y materiales descontados del almacén.");
            return "redirect:/produccion?tab=lotes";
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/produccion?tab=ordenes";
        }
    }

    @PostMapping("/lotes/{id}/avanzar")
    public String avanzarEtapa(@PathVariable Integer id,
                               @RequestParam(required = false) String observacion,
                               Authentication auth,
                               RedirectAttributes ra) {
        try {
            produccionService.avanzarEtapa(id, observacion, auth.getName());
            ra.addFlashAttribute("exito", "Lote avanzado a la siguiente etapa.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/produccion?tab=lotes";
    }

        @PostMapping("/lotes/{id}/consumo-real")
    public String confirmarConsumoReal(@PathVariable Integer id,
                                       @RequestParam("consumoIds") List<Long> consumoIds,
                                       @RequestParam("cantidadesReales") List<BigDecimal> cantidadesReales,
                                       @RequestParam(value = "mermas", required = false) List<BigDecimal> mermas,
                                       @RequestParam(required = false) String observacion,
                                       Authentication auth,
                                       RedirectAttributes ra) {
        try {
            produccionService.confirmarConsumoReal(id, consumoIds, cantidadesReales, mermas,
                    observacion, auth.getName());
            ra.addFlashAttribute("exito", "Consumo real confirmado. El stock se ajustó según devolución o consumo adicional.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/produccion?tab=lotes";
    }

    @PostMapping("/calidad/registrar")
    public String registrarCalidad(@RequestParam Integer idLote,
                                   @RequestParam Integer cantidadAprobada,
                                   @RequestParam(defaultValue = "0") Integer cantidadReparable,
                                   @RequestParam(defaultValue = "0") Integer cantidadDefectuosa,
                                   @RequestParam(required = false) Integer idTipoDefecto,
                                   @RequestParam(required = false) String observacion,
                                   Authentication auth,
                                   RedirectAttributes ra) {
        try {
            produccionService.registrarControlCalidad(idLote, cantidadAprobada, cantidadReparable,
                    cantidadDefectuosa, idTipoDefecto, observacion, auth.getName());
            ra.addFlashAttribute("exito", "Control de calidad guardado: los pares aprobados ya se sumaron al stock terminado.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/produccion?tab=calidad";
    }
}