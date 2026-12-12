package com.vyro.app.controller;

import com.vyro.app.service.CatalogoService;
import com.vyro.app.service.ClienteService;
import com.vyro.app.service.PedidoService;
import com.vyro.app.service.ReservaService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/pedidos")
public class PedidoController {

    private final PedidoService pedidoService;
    private final ClienteService clienteService;
    private final CatalogoService catalogoService;
    private final ReservaService reservaService;

    public PedidoController(PedidoService pedidoService,
                            ClienteService clienteService,
                            CatalogoService catalogoService,
                            ReservaService reservaService) {
        this.pedidoService = pedidoService;
        this.clienteService = clienteService;
        this.catalogoService = catalogoService;
        this.reservaService = reservaService;
    }

    @GetMapping
    public String verPedidos(Model model) {
        model.addAttribute("pedidos", pedidoService.listarPedidos());
        model.addAttribute("clientes", clienteService.listarActivos());
        model.addAttribute("inventarios", catalogoService.listarInventario());
        Map<Integer, ReservaService.PedidoAtencion> atenciones = reservaService.listarPedidosPorAtender()
                .stream()
                .collect(Collectors.toMap(ReservaService.PedidoAtencion::idPedido, Function.identity()));
        model.addAttribute("atenciones", atenciones);
        return "pedidos";
    }

    @PostMapping("/crear")
    public String crearPedido(@RequestParam Integer idCliente,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaEntregaEstimada,
                              @RequestParam(required = false) String observacion,
                              @RequestParam List<Integer> varianteIds,
                              @RequestParam List<Integer> cantidades,
                              @RequestParam List<BigDecimal> precios,
                              @RequestParam(required = false) List<String> basesPrecio,
                              Authentication auth,
                              RedirectAttributes ra) {
        try {
            pedidoService.crearPedido(idCliente, fechaEntregaEstimada, observacion,
                    varianteIds, cantidades, precios, basesPrecio, auth.getName());
            ra.addFlashAttribute("exito", "Pedido registrado correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/pedidos";
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstado(@PathVariable Integer id,
                                @RequestParam String estado,
                                RedirectAttributes ra) {
        try {
            pedidoService.cambiarEstado(id, estado);
            ra.addFlashAttribute("exito", "Estado del pedido actualizado a " + estado + ".");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/pedidos";
    }

    @PostMapping("/{id}/entregar")
    public String entregarPedido(@PathVariable Integer id,
                                 Authentication auth,
                                 RedirectAttributes ra) {
        try {
            pedidoService.entregarPedido(id, auth.getName());
            ra.addFlashAttribute("exito",
                    "Pedido entregado: se descontó el stock físico y se consumieron sus reservas.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/pedidos";
    }
}