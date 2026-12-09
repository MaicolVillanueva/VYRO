package com.vyro.app.controller;

import com.vyro.app.entity.LiquidacionTrabajador;
import com.vyro.app.entity.Pedido;
import com.vyro.app.entity.Venta;
import com.vyro.app.repository.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ComprobanteController {

    private final VentaRepository ventaRepo;
    private final PedidoRepository pedidoRepo;
    private final LiquidacionTrabajadorRepository liquidacionRepo;
    private final RegistroTrabajoRepository registroTrabajoRepo;
    private final MovimientoTrabajadorRepository movimientoTrabajadorRepo;

    public ComprobanteController(VentaRepository ventaRepo,
                                 PedidoRepository pedidoRepo,
                                 LiquidacionTrabajadorRepository liquidacionRepo,
                                 RegistroTrabajoRepository registroTrabajoRepo,
                                 MovimientoTrabajadorRepository movimientoTrabajadorRepo) {
        this.ventaRepo = ventaRepo;
        this.pedidoRepo = pedidoRepo;
        this.liquidacionRepo = liquidacionRepo;
        this.registroTrabajoRepo = registroTrabajoRepo;
        this.movimientoTrabajadorRepo = movimientoTrabajadorRepo;
    }

    @GetMapping("/ventas/{id}/comprobante")
    public String notaVenta(@PathVariable Integer id, Model model, RedirectAttributes ra) {
        Venta venta = ventaRepo.findById(id).orElse(null);
        if (venta == null) {
            ra.addFlashAttribute("error", "Venta no encontrada.");
            return "redirect:/ventas";
        }
        model.addAttribute("venta", venta);
        return "comprobante_venta";
    }

    @GetMapping("/pedidos/{id}/comprobante")
    public String ordenPedido(@PathVariable Integer id, Model model, RedirectAttributes ra) {
        Pedido pedido = pedidoRepo.findById(id).orElse(null);
        if (pedido == null) {
            ra.addFlashAttribute("error", "Pedido no encontrado.");
            return "redirect:/pedidos";
        }
        model.addAttribute("pedido", pedido);
        return "comprobante_pedido";
    }

    @GetMapping("/pagos-trabajadores/liquidaciones/{id}/recibo")
    public String reciboLiquidacion(@PathVariable Integer id, Model model, RedirectAttributes ra) {
        LiquidacionTrabajador liq = liquidacionRepo.findById(id).orElse(null);
        if (liq == null) {
            ra.addFlashAttribute("error", "Liquidación no encontrada.");
            return "redirect:/pagos-trabajadores";
        }
        model.addAttribute("liq", liq);
        model.addAttribute("trabajos", registroTrabajoRepo.findByLiquidacionIdLiquidacionOrderByFechaAsc(id));
        model.addAttribute("movimientos", movimientoTrabajadorRepo.findByLiquidacionIdLiquidacionOrderByFechaAsc(id));
        return "comprobante_liquidacion";
    }
}