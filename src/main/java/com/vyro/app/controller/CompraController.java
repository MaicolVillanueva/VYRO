package com.vyro.app.controller;

import com.vyro.app.entity.OrdenCompra;
import com.vyro.app.entity.ProveedorMaterial;
import com.vyro.app.service.CompraService;
import com.vyro.app.service.MaterialService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/compras")
public class CompraController {

    private final CompraService compraService;
    private final MaterialService materialService;

    public CompraController(CompraService compraService, MaterialService materialService) {
        this.compraService = compraService;
        this.materialService = materialService;
    }

    @GetMapping
    public String verCompras(@RequestParam(required = false) Integer recibir, Model model) {
        List<OrdenCompra> ordenes = compraService.listarOrdenes();

        long ordenesPendientes = ordenes.stream().filter(OrdenCompra::isPuedeRecibir).count();
        BigDecimal totalComprado = ordenes.stream()
                .filter(o -> !"CANCELADA".equals(o.getEstado()))
                .map(OrdenCompra::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        OrdenCompra ordenARecibir = null;
        if (recibir != null) {
            OrdenCompra encontrada = compraService.buscarPorId(recibir).orElse(null);
            if (encontrada != null && encontrada.isPuedeRecibir()) {
                ordenARecibir = encontrada;
            }
        }

        // Mapa "idProveedor-idMaterial" -> precioReferencia para autocompletar precios pactados
        Map<String, BigDecimal> preciosProveedor = new HashMap<>();
        for (ProveedorMaterial pm : materialService.listarRelacionesProveedorMaterial()) {
            if (pm.getPrecioReferencia() != null) {
                preciosProveedor.put(
                        pm.getProveedor().getIdProveedor() + "-" + pm.getMaterial().getIdMaterial(),
                        pm.getPrecioReferencia()
                );
            }
        }

        model.addAttribute("proveedores", materialService.listarProveedoresActivos());
        model.addAttribute("materiales", materialService.listarMaterialesActivos());
        model.addAttribute("preciosProveedor", preciosProveedor);
        model.addAttribute("ordenes", ordenes);
        model.addAttribute("ordenARecibir", ordenARecibir);
        model.addAttribute("recepciones", compraService.listarUltimasRecepciones());
        model.addAttribute("ordenesPendientes", ordenesPendientes);
        model.addAttribute("totalComprado", totalComprado);
        model.addAttribute("totalRecepciones", compraService.listarUltimasRecepciones().size());
        return "compras";
    }

    @PostMapping("/crear")
    public String crearOrden(@RequestParam Integer idProveedor,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaEstimada,
                             @RequestParam(required = false) String observacion,
                             @RequestParam("materialIds") List<Integer> materialIds,
                             @RequestParam("cantidades") List<BigDecimal> cantidades,
                             @RequestParam("precios") List<BigDecimal> precios,
                             Authentication auth,
                             RedirectAttributes ra) {
        try {
            compraService.crearOrdenCompra(idProveedor, fechaEstimada, observacion,
                    materialIds, cantidades, precios, auth.getName());
            ra.addFlashAttribute("exito", "Orden de compra registrada correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/compras";
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstado(@PathVariable Integer id,
                                @RequestParam String estado,
                                RedirectAttributes ra) {
        try {
            compraService.cambiarEstadoManual(id, estado);
            ra.addFlashAttribute("exito", "Estado de la orden actualizado.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/compras";
    }

    @PostMapping("/recibir")
    public String registrarRecepcion(@RequestParam Integer idOrdenCompra,
                                     @RequestParam(required = false) String numeroDocumento,
                                     @RequestParam(required = false) String observacion,
                                     @RequestParam("detalleIds") List<Integer> detalleIds,
                                     @RequestParam("cantidadesRecibidas") List<String> cantidadesRecibidas,
                                     Authentication auth,
                                     RedirectAttributes ra) {
        try {
            compraService.registrarRecepcion(idOrdenCompra, numeroDocumento, observacion,
                    detalleIds, cantidadesRecibidas, auth.getName());
            ra.addFlashAttribute("exito", "Recepción registrada: el inventario y costo promedio se actualizaron automáticamente.");
            return "redirect:/compras";
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/compras?recibir=" + idOrdenCompra;
        }
    }
}