package com.vyro.app.controller;

import com.vyro.app.entity.InventarioMaterial;
import com.vyro.app.entity.Material;
import com.vyro.app.entity.Proveedor;
import com.vyro.app.service.MaterialService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

@Controller
@RequestMapping("/materiales")
public class MaterialController {

    private final MaterialService materialService;

    public MaterialController(MaterialService materialService) {
        this.materialService = materialService;
    }

    @GetMapping
    public String verModulo(@RequestParam(required = false) Integer editarMaterial,
                            @RequestParam(required = false) Integer editarProveedor,
                            @RequestParam(defaultValue = "inventario") String tab,
                            Model model) {
        List<InventarioMaterial> inventarios = materialService.listarInventario();
        List<InventarioMaterial> inventariosActivos = inventarios.stream()
                .filter(i -> Boolean.TRUE.equals(i.getMaterial().getEstado()))
                .toList();

        long alertasStock = inventariosActivos.stream().filter(InventarioMaterial::isStockCritico).count();
        BigDecimal valorTotal = inventariosActivos.stream()
                .map(InventarioMaterial::getValorStock)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Material matForm = new Material();
        BigDecimal stockMinimoForm = BigDecimal.TEN;
        if (editarMaterial != null) {
            InventarioMaterial invEditar = materialService.buscarInventarioPorMaterialId(editarMaterial).orElse(null);
            if (invEditar != null) {
                matForm = invEditar.getMaterial();
                stockMinimoForm = invEditar.getStockMinimo();
            }
        }

        Proveedor provForm = (editarProveedor != null)
                ? materialService.buscarProveedorPorId(editarProveedor).orElse(new Proveedor())
                : new Proveedor();

        String tabFinal = editarMaterial != null ? "inventario"
                : (editarProveedor != null ? "proveedores" : tab);

        model.addAttribute("tabActiva", tabFinal);
        model.addAttribute("unidades", materialService.listarUnidadesActivas());
        model.addAttribute("materialesActivos", materialService.listarMaterialesActivos());
        model.addAttribute("inventarios", inventarios);
        model.addAttribute("inventariosActivos", inventariosActivos);
        model.addAttribute("materialForm", matForm);
        model.addAttribute("stockMinimoForm", stockMinimoForm);
        model.addAttribute("movimientos", materialService.listarUltimosMovimientos());
        model.addAttribute("proveedores", materialService.listarProveedores());
        model.addAttribute("proveedoresActivos", materialService.listarProveedoresActivos());
        model.addAttribute("proveedorForm", provForm);
        model.addAttribute("relaciones", materialService.listarRelacionesProveedorMaterial());

        model.addAttribute("totalMateriales", inventariosActivos.size());
        model.addAttribute("alertasStock", alertasStock);
        model.addAttribute("valorInventario", valorTotal);
        return "materiales";
    }

    @PostMapping("/guardar")
    public String guardarMaterial(@RequestParam(required = false) Integer idMaterial,
                                  @RequestParam String codigo,
                                  @RequestParam String nombre,
                                  @RequestParam Integer idUnidad,
                                  @RequestParam(defaultValue = "0") BigDecimal costoPromedio,
                                  @RequestParam(defaultValue = "0") BigDecimal stockMinimo,
                                  @RequestParam(defaultValue = "0") BigDecimal stockInicial,
                                  @RequestParam(required = false) String descripcion,
                                  Authentication authentication,
                                  RedirectAttributes ra) {
        try {
            materialService.guardarMaterial(idMaterial, codigo, nombre, idUnidad, costoPromedio,
                    stockMinimo, descripcion, stockInicial,
                    authentication != null ? authentication.getName() : null);
            ra.addFlashAttribute("exito", idMaterial == null
                    ? "Material registrado correctamente."
                    : "Precio y datos del material actualizados.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/materiales?tab=inventario";
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstadoMaterial(@PathVariable Integer id, RedirectAttributes ra) {
        try {
            materialService.cambiarEstadoMaterial(id);
            ra.addFlashAttribute("exito", "Estado del material actualizado.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/materiales?tab=inventario";
    }

    @PostMapping("/movimientos")
    public String registrarMovimiento(@RequestParam Integer idMaterial,
                                      @RequestParam String tipoMovimiento,
                                      @RequestParam BigDecimal cantidad,
                                      @RequestParam(required = false) String motivo,
                                      Authentication auth,
                                      RedirectAttributes ra) {
        try {
            materialService.registrarMovimiento(idMaterial, tipoMovimiento, cantidad, motivo, "MANUAL", null, auth.getName());
            ra.addFlashAttribute("exito", "Inventario de materia prima actualizado.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/materiales?tab=inventario";
    }

    @PostMapping("/proveedores/guardar")
    public String guardarProveedor(@RequestParam(required = false) Integer idProveedor,
                                   @RequestParam String ruc,
                                   @RequestParam String razonSocial,
                                   @RequestParam(required = false) String telefono,
                                   @RequestParam(required = false) String correo,
                                   @RequestParam(required = false) String direccion,
                                   RedirectAttributes ra) {
        try {
            materialService.guardarProveedor(idProveedor, ruc, razonSocial, telefono, correo, direccion);
            ra.addFlashAttribute("exito", idProveedor == null
                    ? "Proveedor registrado correctamente."
                    : "Proveedor actualizado correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/materiales?tab=proveedores";
    }

    @PostMapping("/proveedores/{id}/estado")
    public String cambiarEstadoProveedor(@PathVariable Integer id, RedirectAttributes ra) {
        try {
            materialService.cambiarEstadoProveedor(id);
            ra.addFlashAttribute("exito", "Estado del proveedor actualizado.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/materiales?tab=proveedores";
    }

    @PostMapping("/proveedores/vincular")
    public String vincularMaterial(@RequestParam Integer idProveedor,
                                   @RequestParam Integer idMaterial,
                                   @RequestParam(required = false) BigDecimal precioReferencia,
                                   @RequestParam(required = false) Integer tiempoEntregaDias,
                                   RedirectAttributes ra) {
        try {
            materialService.vincularProveedorMaterial(idProveedor, idMaterial, precioReferencia, tiempoEntregaDias);
            ra.addFlashAttribute("exito", "Material asociado al proveedor correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/materiales?tab=proveedores";
    }
}