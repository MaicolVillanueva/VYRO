package com.vyro.app.controller;

import com.vyro.app.service.MetaVentaService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
@RequestMapping("/metas")
public class MetaVentaController {

    private final MetaVentaService metaService;

    public MetaVentaController(MetaVentaService metaService) {
        this.metaService = metaService;
    }

    @GetMapping
    public String verMetas(@RequestParam(required = false) Integer anio,
                           @RequestParam(required = false) Integer mes,
                           Model model) {
        LocalDate hoy = LocalDate.now();
        int anioSel = (anio != null) ? anio : hoy.getYear();
        int mesSel = (mes != null && mes >= 1 && mes <= 12) ? mes : hoy.getMonthValue();

        model.addAttribute("anioSel", anioSel);
        model.addAttribute("mesSel", mesSel);
        model.addAttribute("resumen", metaService.obtenerResumenMes(anioSel, mesSel));
        model.addAttribute("comparativas", metaService.obtenerComparativasCrecimiento());
        model.addAttribute("historialMetas", metaService.listarTodas());
        return "metas";
    }

    @PostMapping("/guardar")
    public String guardarMeta(@RequestParam Integer anio,
                              @RequestParam Integer mes,
                              @RequestParam(defaultValue = "0") Integer metaPares,
                              @RequestParam(defaultValue = "0") BigDecimal metaIngresos,
                              @RequestParam(defaultValue = "0") BigDecimal crecimientoEsperadoPct,
                              @RequestParam(defaultValue = "6") Integer diasOperativosSemana,
                              @RequestParam(required = false) String observacion,
                              RedirectAttributes ra) {
        try {
            metaService.guardarMeta(anio, mes, metaPares, metaIngresos,
                    crecimientoEsperadoPct, diasOperativosSemana, observacion);
            ra.addFlashAttribute("exito", "Meta comercial guardada y objetivos diarios recalculados.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/metas?anio=" + anio + "&mes=" + mes;
    }
}