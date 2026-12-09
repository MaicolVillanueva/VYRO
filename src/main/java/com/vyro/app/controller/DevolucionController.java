package com.vyro.app.controller;

import com.vyro.app.entity.DevolucionCliente;
import com.vyro.app.service.CatalogoService;
import com.vyro.app.service.DevolucionService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

@Controller
@RequestMapping("/devoluciones")
public class DevolucionController {

    private final DevolucionService devolucionService;
    private final CatalogoService catalogoService;

    public DevolucionController(DevolucionService devolucionService,
                                CatalogoService catalogoService) {
        this.devolucionService = devolucionService;
        this.catalogoService = catalogoService;
    }

    @GetMapping
    public String verDevoluciones(@RequestParam(required = false) Integer ventaId, Model model) {
        List<DevolucionCliente> devoluciones = devolucionService.listarTodas();

        long totalCambios = devoluciones.stream()
                .filter(d -> "CAMBIO".equals(d.getTipoOperacion())).count();
        long totalDevoluciones = devoluciones.stream()
                .filter(d -> "DEVOLUCION".equals(d.getTipoOperacion())).count();
        int totalPares = devoluciones.stream()
                .mapToInt(DevolucionCliente::getTotalPares).sum();
        BigDecimal totalMontoDevuelto = devoluciones.stream()
                .map(DevolucionCliente::getMontoDevuelto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        model.addAttribute("devoluciones", devoluciones);
        model.addAttribute("ventasDisponibles", devolucionService.listarVentasParaDevolucion());
        model.addAttribute("inventarios", catalogoService.listarInventario());
        model.addAttribute("ventaPreseleccionada", ventaId);
        model.addAttribute("totalCambios", totalCambios);
        model.addAttribute("totalDevoluciones", totalDevoluciones);
        model.addAttribute("totalPares", totalPares);
        model.addAttribute("totalMontoDevuelto", totalMontoDevuelto);
        return "devoluciones";
    }

    @PostMapping("/registrar")
    public String registrar(@RequestParam Integer idVenta,
                            @RequestParam String tipoOperacion,
                            @RequestParam Integer idVarianteDevuelta,
                            @RequestParam(required = false) Integer idVarianteCambio,
                            @RequestParam Integer cantidad,
                            @RequestParam(defaultValue = "BUEN_ESTADO") String condicionProducto,
                            @RequestParam(defaultValue = "false") boolean ajustarSaldoVenta,
                            @RequestParam String motivo,
                            @RequestParam(required = false) String observacion,
                            Authentication auth,
                            RedirectAttributes ra) {
        try {
            devolucionService.registrarOperacion(idVenta, tipoOperacion, idVarianteDevuelta,
                    idVarianteCambio, cantidad, condicionProducto, ajustarSaldoVenta,
                    motivo, observacion, auth.getName());
            ra.addFlashAttribute("exito", "CAMBIO".equalsIgnoreCase(tipoOperacion)
                    ? "Cambio de talla/color registrado y stock actualizado."
                    : "Devolución registrada correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/devoluciones";
    }
}