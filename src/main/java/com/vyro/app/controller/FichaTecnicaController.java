package com.vyro.app.controller;

import com.vyro.app.entity.FichaTecnica;
import com.vyro.app.service.CatalogoService;
import com.vyro.app.service.FichaTecnicaService;
import com.vyro.app.service.MaterialService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

@Controller
@RequestMapping("/fichas")
public class FichaTecnicaController {

    private final FichaTecnicaService fichaService;
    private final CatalogoService catalogoService;
    private final MaterialService materialService;

    public FichaTecnicaController(FichaTecnicaService fichaService,
                                  CatalogoService catalogoService,
                                  MaterialService materialService) {
        this.fichaService = fichaService;
        this.catalogoService = catalogoService;
        this.materialService = materialService;
    }

    @GetMapping
    public String verFichas(@RequestParam(required = false) Integer baseFichaId,
                            @RequestParam(required = false) Integer simModeloId,
                            @RequestParam(required = false) Integer simPares,
                            @RequestParam(required = false) BigDecimal simCantidad,
                            @RequestParam(required = false, defaultValue = "PAR") String simBase,
                            Model model) {
        List<FichaTecnica> fichas = fichaService.listarTodas();
        List<FichaTecnica> fichasActivas = fichaService.listarActivas();

        FichaTecnica fichaBase = (baseFichaId != null)
                ? fichaService.buscarPorId(baseFichaId).orElse(null)
                : null;

        FichaTecnicaService.ResultadoSimulacion simulacion = null;
        String errorSimulacion = null;
        String baseNormalizada = "DOCENA".equalsIgnoreCase(simBase) ? "DOCENA" : "PAR";
        BigDecimal cantidadFormulario = simCantidad;
        boolean ejecutarSimulacion = simCantidad != null;

        if (cantidadFormulario == null && simPares != null) {
            // Compatibilidad con enlaces antiguos: simPares se interpreta como pares.
            cantidadFormulario = BigDecimal.valueOf(simPares);
            baseNormalizada = "PAR";
            ejecutarSimulacion = true;
        }
        if (cantidadFormulario == null) {
            cantidadFormulario = BigDecimal.valueOf(12);
            baseNormalizada = "PAR";
        }

        if (simModeloId != null && ejecutarSimulacion) {
            try {
                simulacion = fichaService.simularProduccion(simModeloId, cantidadFormulario, baseNormalizada);
            } catch (IllegalArgumentException e) {
                errorSimulacion = e.getMessage();
            }
        }

        model.addAttribute("modelos", catalogoService.listarModelosActivos());
        model.addAttribute("materiales", materialService.listarMaterialesActivos());
        model.addAttribute("fichas", fichas);
        model.addAttribute("fichasActivas", fichasActivas);
        model.addAttribute("fichaBase", fichaBase);
        model.addAttribute("simulacion", simulacion);
        model.addAttribute("errorSimulacion", errorSimulacion);
        model.addAttribute("simModeloId", simModeloId);
        model.addAttribute("simPares", simPares != null ? simPares : 100);
        model.addAttribute("simCantidad", cantidadFormulario);
        model.addAttribute("simBase", baseNormalizada);
        return "fichas";
    }

    @PostMapping("/guardar")
    public String guardarFicha(@RequestParam Integer idModelo,
                               @RequestParam(required = false) String observacion,
                               @RequestParam(required = false) BigDecimal costoManoObraPorDocena,
                               @RequestParam(required = false) BigDecimal otrosGastosPorDocena,
                               @RequestParam(required = false) BigDecimal costoManoObraPorPar,
                               @RequestParam(required = false) BigDecimal otrosGastosPorPar,
                               @RequestParam("materialIds") List<Integer> materialIds,
                               @RequestParam("cantidadesOriginales") List<BigDecimal> cantidadesOriginales,
                               @RequestParam(value = "basesConsumo", required = false) List<String> basesConsumo,
                               RedirectAttributes ra) {
        try {
            // Regla: registro principal por docena; por par se calcula/valida para compatibilidad.
            BigDecimal manoObraPar = resolverCostoPorPar(costoManoObraPorDocena, costoManoObraPorPar, "mano de obra");
            BigDecimal otrosPar = resolverCostoPorPar(otrosGastosPorDocena, otrosGastosPorPar, "otros gastos");
            fichaService.guardarNuevaVersion(idModelo, observacion,
                    manoObraPar, otrosPar,
                    materialIds, cantidadesOriginales, basesConsumo);
            ra.addFlashAttribute("exito", "Ficha técnica guardada y activada correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/fichas";
    }

    BigDecimal resolverCostoPorPar(BigDecimal porDocena, BigDecimal porPar, String campo) {
        if (porDocena != null && porDocena.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El costo de " + campo + " por docena no puede ser negativo.");
        }
        if (porPar != null && porPar.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El costo de " + campo + " por par no puede ser negativo.");
        }

        boolean docenaPresente = porDocena != null;
        boolean parPresente = porPar != null;
        BigDecimal docena = docenaPresente ? porDocena : BigDecimal.ZERO;
        BigDecimal par = parPresente ? porPar : BigDecimal.ZERO;

        // Ambos presentes: deben ser coherentes (docena/12 == par).
        if (docenaPresente && parPresente) {
            BigDecimal esperado = docena.divide(new BigDecimal("12"), 8, java.math.RoundingMode.HALF_UP);
            if (esperado.subtract(par).abs().compareTo(new BigDecimal("0.01")) > 0) {
                throw new IllegalArgumentException("El costo de " + campo + " por par no coincide con el valor por docena.");
            }
            // Fuente principal: docena.
            return esperado;
        }

        // Solo docena: calcular par.
        if (docenaPresente) {
            return docena.divide(new BigDecimal("12"), 8, java.math.RoundingMode.HALF_UP);
        }

        // Solo par (compatibilidad con registros/formularios antiguos): aceptar.
        if (parPresente) {
            return par;
        }

        return BigDecimal.ZERO;
    }

}