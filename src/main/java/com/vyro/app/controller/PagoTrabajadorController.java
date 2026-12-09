package com.vyro.app.controller;

import com.vyro.app.service.PagoTrabajadorService;
import com.vyro.app.service.TrabajadorService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;

@Controller
@RequestMapping("/pagos-trabajadores")
public class PagoTrabajadorController {

    private final PagoTrabajadorService pagoService;
    private final TrabajadorService trabajadorService;

    public PagoTrabajadorController(PagoTrabajadorService pagoService,
                                    TrabajadorService trabajadorService) {
        this.pagoService = pagoService;
        this.trabajadorService = trabajadorService;
    }

    @GetMapping
    public String verModulo(@RequestParam(required = false) Integer trabajadorId, Model model) {
        LocalDate hoy = LocalDate.now();
        LocalDate lunesSemana = hoy.with(DayOfWeek.MONDAY);

        model.addAttribute("trabajadorFiltro", trabajadorId);
        model.addAttribute("trabajadoresActivos", trabajadorService.listarActivos());
        model.addAttribute("todosTrabajadores", trabajadorService.listarTodos());
        model.addAttribute("tarifasActivas", pagoService.listarTarifasActivas());
        model.addAttribute("trabajos", pagoService.listarTrabajos(trabajadorId));
        model.addAttribute("movimientos", pagoService.listarMovimientos(trabajadorId));
        model.addAttribute("liquidaciones", pagoService.listarLiquidaciones(trabajadorId));
        model.addAttribute("pagos", pagoService.listarPagos(trabajadorId));

        model.addAttribute("totalSinLiquidar", pagoService.totalSinLiquidar(trabajadorId));
        model.addAttribute("totalAdelantosPendientes", pagoService.totalAdelantosPendientes(trabajadorId));
        model.addAttribute("totalPorPagar", pagoService.totalPorPagarLiquidaciones(trabajadorId));

        model.addAttribute("lunesSemana", lunesSemana);
        model.addAttribute("hoy", hoy);
        return "pagos_trabajadores";
    }

    @PostMapping("/trabajo")
    public String registrarTrabajo(@RequestParam Integer idTrabajador,
                                   @RequestParam Integer idTarifa,
                                   @RequestParam BigDecimal cantidad,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaTrabajo,
                                   @RequestParam(required = false) String observacion,
                                   @RequestParam(required = false) Integer trabajadorId,
                                   RedirectAttributes ra) {
        try {
            pagoService.registrarTrabajo(idTrabajador, idTarifa, cantidad, fechaTrabajo, observacion);
            ra.addFlashAttribute("exito", "Producción al destajo registrada correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return redirigir(trabajadorId);
    }

    @PostMapping("/movimiento")
    public String registrarMovimiento(@RequestParam Integer idTrabajador,
                                      @RequestParam String tipoMovimiento,
                                      @RequestParam BigDecimal monto,
                                      @RequestParam(required = false) String motivo,
                                      @RequestParam(required = false) Integer trabajadorId,
                                      Authentication auth,
                                      RedirectAttributes ra) {
        try {
            pagoService.registrarMovimiento(idTrabajador, tipoMovimiento, monto, motivo, auth.getName());
            ra.addFlashAttribute("exito", "Movimiento registrado (se descontará en la próxima liquidación).");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return redirigir(trabajadorId);
    }

    @PostMapping("/liquidar")
    public String generarLiquidacion(@RequestParam Integer idTrabajador,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin,
                                     @RequestParam(required = false) Integer trabajadorId,
                                     RedirectAttributes ra) {
        try {
            pagoService.generarLiquidacion(idTrabajador, fechaInicio, fechaFin);
            ra.addFlashAttribute("exito", "Liquidación generada aplicando adelantos y descuentos pendientes.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return redirigir(trabajadorId);
    }

    @PostMapping("/abonar")
    public String registrarPago(@RequestParam Integer idLiquidacion,
                                @RequestParam BigDecimal monto,
                                @RequestParam String metodoPago,
                                @RequestParam(required = false) String referencia,
                                @RequestParam(required = false) String observacion,
                                @RequestParam(required = false) Integer trabajadorId,
                                Authentication auth,
                                RedirectAttributes ra) {
        try {
            pagoService.registrarPago(idLiquidacion, monto, metodoPago, referencia, observacion, auth.getName());
            ra.addFlashAttribute("exito", "Pago registrado correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return redirigir(trabajadorId);
    }

    private String redirigir(Integer trabajadorId) {
        return trabajadorId != null
                ? "redirect:/pagos-trabajadores?trabajadorId=" + trabajadorId
                : "redirect:/pagos-trabajadores";
    }
}