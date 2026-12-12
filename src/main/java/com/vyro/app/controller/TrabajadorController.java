package com.vyro.app.controller;

import com.vyro.app.entity.Trabajador;
import com.vyro.app.service.TrabajadorService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
@RequestMapping("/trabajadores")
public class TrabajadorController {

    private final TrabajadorService trabajadorService;

    public TrabajadorController(TrabajadorService trabajadorService) {
        this.trabajadorService = trabajadorService;
    }

    @GetMapping
    public String listar(@RequestParam(required = false) Integer editar, Model model) {
        Trabajador form = (editar != null)
                ? trabajadorService.buscarPorId(editar).orElse(new Trabajador())
                : new Trabajador();

        model.addAttribute("trabajadorForm", form);
        model.addAttribute("trabajadores", trabajadorService.listarTodos());
        model.addAttribute("trabajadoresActivos", trabajadorService.listarActivos());
        model.addAttribute("areas", trabajadorService.listarAreasActivas());
        model.addAttribute("modalidades", trabajadorService.listarModalidadesActivas());
        model.addAttribute("etapas", trabajadorService.listarEtapasActivas());
        model.addAttribute("modelos", trabajadorService.listarModelosActivos());
        model.addAttribute("tarifas", trabajadorService.listarTarifas());
        return "trabajadores";
    }

    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Integer idTrabajador,
                          @RequestParam Integer idArea,
                          @RequestParam String tipoDocumento,
                          @RequestParam String numeroDocumento,
                          @RequestParam String nombres,
                          @RequestParam String apellidos,
                          @RequestParam(required = false) String telefono,
                          @RequestParam(required = false) String direccion,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaIngreso,
                          @RequestParam(required = false) String especialidad,
                          RedirectAttributes ra) {
        try {
            trabajadorService.guardarTrabajador(idTrabajador, idArea, tipoDocumento, numeroDocumento,
                    nombres, apellidos, telefono, direccion, fechaIngreso, especialidad);
            ra.addFlashAttribute("exito", idTrabajador == null
                    ? "Trabajador registrado correctamente."
                    : "Datos del trabajador actualizados.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/trabajadores";
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstado(@PathVariable Integer id, RedirectAttributes ra) {
        try {
            trabajadorService.cambiarEstado(id);
            ra.addFlashAttribute("exito", "Estado del trabajador actualizado.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/trabajadores";
    }

    @PostMapping("/tarifas")
    public String asignarTarifa(@RequestParam(required = false) Integer idTrabajador,
                                @RequestParam(required = false) Integer idModelo,
                                @RequestParam Integer idModalidad,
                                @RequestParam(required = false) Integer idEtapa,
                                @RequestParam BigDecimal monto,
                                @RequestParam(required = false, defaultValue = "PAR") String baseCalculo,
                                @RequestParam(required = false, defaultValue = "TRABAJADOS") String tipoCantidadPago,
                                @RequestParam(required = false, defaultValue = "FRACCION_EXACTA") String reglaFraccion,
                                @RequestParam(required = false, defaultValue = "SEGUN_LIQUIDACION") String frecuenciaPago,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
                                RedirectAttributes ra) {
        try {
            trabajadorService.asignarTarifa(idTrabajador, idModelo, idModalidad, idEtapa, monto, fechaInicio,
                    baseCalculo, tipoCantidadPago, reglaFraccion, frecuenciaPago);
            ra.addFlashAttribute("exito", "Tarifa de pago asignada correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/trabajadores";
    }

    @PostMapping("/tarifas/{id}/desactivar")
    public String desactivarTarifa(@PathVariable Integer id, RedirectAttributes ra) {
        try {
            trabajadorService.desactivarTarifa(id);
            ra.addFlashAttribute("exito", "Tarifa cerrada (conservada en historial).");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/trabajadores";
    }
}