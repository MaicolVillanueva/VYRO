package com.vyro.app.controller;

import com.vyro.app.entity.Venta;
import com.vyro.app.service.CatalogoService;
import com.vyro.app.service.ClienteService;
import com.vyro.app.service.VentaService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Controller
public class VentaController {

    private final VentaService ventaService;
    private final ClienteService clienteService;
    private final CatalogoService catalogoService;

    public VentaController(VentaService ventaService,
                           ClienteService clienteService,
                           CatalogoService catalogoService) {
        this.ventaService = ventaService;
        this.clienteService = clienteService;
        this.catalogoService = catalogoService;
    }

    @GetMapping("/ventas")
    public String verVentas(@RequestParam(required = false) Integer pedidoId, Model model) {
        model.addAttribute("ventas", ventaService.listarVentasActivas());
        model.addAttribute("clientes", clienteService.listarActivos());
        model.addAttribute("inventarios", catalogoService.listarInventario());
        if (pedidoId != null) {
            ventaService.buscarPedido(pedidoId).ifPresent(p -> model.addAttribute("pedidoOrigen", p));
        }
        return "ventas";
    }

    @PostMapping("/ventas/crear")
    public String crearVenta(@RequestParam Integer idCliente,
                             @RequestParam(required = false) Integer idPedido,
                             @RequestParam String tipoVenta,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaVencimiento,
                             @RequestParam(defaultValue = "EFECTIVO") String metodoPagoInicial,
                             @RequestParam(required = false) BigDecimal pagoInicial,
                             @RequestParam(required = false) String referenciaInicial,
                             @RequestParam(defaultValue = "false") boolean autorizarExcesoCredito,
                             @RequestParam List<Integer> varianteIds,
                             @RequestParam List<Integer> cantidades,
                             @RequestParam List<BigDecimal> precios,
                             @RequestParam(required = false) List<String> basesPrecio,
                             Authentication auth,
                             RedirectAttributes ra) {
        try {
            ventaService.registrarVenta(idCliente, idPedido, tipoVenta, fechaVencimiento,
                    metodoPagoInicial, pagoInicial, referenciaInicial, autorizarExcesoCredito,
                    varianteIds, cantidades, precios, basesPrecio, auth.getName());
            ra.addFlashAttribute("exito", "Venta registrada y stock descontado correctamente.");
            return "redirect:/ventas";
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return idPedido != null ? "redirect:/ventas?pedidoId=" + idPedido : "redirect:/ventas";
        }
    }

    @GetMapping("/cobranzas")
    public String verCobranzas(@RequestParam(required = false) Integer clienteId, Model model) {
        List<Venta> cuentas = (clienteId != null)
                ? ventaService.listarVentasPorCliente(clienteId)
                : ventaService.listarVentasConSaldo();

        BigDecimal totalPorCobrar = cuentas.stream()
                .map(Venta::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalVencido = cuentas.stream()
                .filter(v -> "VENCIDO".equals(v.getEstadoCalculado()))
                .map(Venta::getSaldoPendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        model.addAttribute("cuentas", cuentas);
        model.addAttribute("clientes", clienteService.listarTodos());
        model.addAttribute("clienteFiltro", clienteId);
        model.addAttribute("totalPorCobrar", totalPorCobrar);
        model.addAttribute("totalVencido", totalVencido);
        model.addAttribute("ultimosPagos", ventaService.listarUltimosPagos());
        return "cobranzas";
    }

    @PostMapping("/cobranzas/pagar")
    public String registrarPago(@RequestParam Integer idVenta,
                                @RequestParam BigDecimal monto,
                                @RequestParam String metodoPago,
                                @RequestParam(required = false) String referencia,
                                @RequestParam(required = false) String observacion,
                                @RequestParam(required = false) Integer clienteId,
                                Authentication auth,
                                RedirectAttributes ra) {
        try {
            ventaService.registrarPago(idVenta, monto, metodoPago, referencia, observacion, auth.getName());
            ra.addFlashAttribute("exito", "Abono registrado correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return clienteId != null ? "redirect:/cobranzas?clienteId=" + clienteId : "redirect:/cobranzas";
    }
}