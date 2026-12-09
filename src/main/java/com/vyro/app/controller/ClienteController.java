package com.vyro.app.controller;

import com.vyro.app.entity.Cliente;
import com.vyro.app.service.ClienteService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.Map;

@Controller
@RequestMapping("/clientes")
public class ClienteController {

    private final ClienteService clienteService;

    public ClienteController(ClienteService clienteService) {
        this.clienteService = clienteService;
    }

    @GetMapping
    public String listar(@RequestParam(required = false) Integer editar, Model model) {
        var clientes = clienteService.listarTodos();
        Map<Integer, ClienteService.ResumenClienteDto> resumenes = clienteService.mapearResumenesComerciales();
        var ranking = clienteService.obtenerRankingClientes(resumenes);

        long totalVipFrecuente = resumenes.values().stream()
                .filter(r -> "VIP".equals(r.categoria()) || "FRECUENTE".equals(r.categoria()))
                .count();
        long totalConDeuda = resumenes.values().stream()
                .filter(r -> r.deudaActual().compareTo(BigDecimal.ZERO) > 0)
                .count();
        long totalRecompra = resumenes.values().stream()
                .filter(ClienteService.ResumenClienteDto::oportunidadRecompra)
                .count();

        Cliente form = (editar != null)
                ? clienteService.buscarPorId(editar).orElse(new Cliente())
                : new Cliente();

        model.addAttribute("clientes", clientes);
        model.addAttribute("resumenes", resumenes);
        model.addAttribute("rankingClientes", ranking);
        model.addAttribute("totalVipFrecuente", totalVipFrecuente);
        model.addAttribute("totalConDeuda", totalConDeuda);
        model.addAttribute("totalRecompra", totalRecompra);
        model.addAttribute("clienteForm", form);
        return "clientes";
    }

    @GetMapping("/{id}/perfil")
    public String verPerfil(@PathVariable Integer id, Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("perfil", clienteService.obtenerPerfilComercial(id));
            return "cliente_perfil";
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/clientes";
        }
    }

    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Integer idCliente,
                          @RequestParam String tipoDocumento,
                          @RequestParam String numeroDocumento,
                          @RequestParam String nombreRazonSocial,
                          @RequestParam(required = false) String telefono,
                          @RequestParam(required = false) String correo,
                          @RequestParam(required = false) String direccion,
                          @RequestParam(defaultValue = "0") BigDecimal limiteCredito,
                          @RequestParam(defaultValue = "0") Integer diasCredito,
                          RedirectAttributes ra) {
        try {
            clienteService.guardarCliente(idCliente, tipoDocumento, numeroDocumento,
                    nombreRazonSocial, telefono, correo, direccion, limiteCredito, diasCredito);
            ra.addFlashAttribute("exito", idCliente == null
                    ? "Cliente registrado correctamente."
                    : "Cliente actualizado correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/clientes";
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstado(@PathVariable Integer id, RedirectAttributes ra) {
        try {
            clienteService.cambiarEstado(id);
            ra.addFlashAttribute("exito", "Estado del cliente actualizado.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/clientes";
    }
}