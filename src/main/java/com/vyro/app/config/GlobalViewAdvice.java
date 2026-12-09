package com.vyro.app.config;

import com.vyro.app.service.PedidoService;
import com.vyro.app.service.VentaService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalViewAdvice {

    private final PedidoService pedidoService;
    private final VentaService ventaService;

    public GlobalViewAdvice(PedidoService pedidoService, VentaService ventaService) {
        this.pedidoService = pedidoService;
        this.ventaService = ventaService;
    }

    @ModelAttribute("usuarioActual")
    public String usuarioActual(Authentication auth) {
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return "Administrador";
    }

    @ModelAttribute("rolActual")
    public String rolActual(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return "";
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5))
                .findFirst()
                .orElse("");
    }

    @ModelAttribute("rolActualLegible")
    public String rolActualLegible(Authentication auth) {
        return switch (rolActual(auth)) {
            case "ADMINISTRADOR" -> "Administrador";
            case "VENTAS" -> "Ventas";
            case "PRODUCCION" -> "Producción";
            case "ALMACEN" -> "Almacén";
            case "ADMINISTRATIVO" -> "Administrativo";
            default -> "En línea";
        };
    }

    @ModelAttribute("badgePedidos")
    public long badgePedidos(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return 0;
        }
        return pedidoService.listarPedidos().stream()
                .filter(p -> !"ENTREGADO".equals(p.getEstado()) && !"CANCELADO".equals(p.getEstado()))
                .count();
    }

    @ModelAttribute("badgeDeudas")
    public long badgeDeudas(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return 0;
        }
        return ventaService.listarVentasConSaldo().size();
    }
}