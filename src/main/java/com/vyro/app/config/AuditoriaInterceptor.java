package com.vyro.app.config;

import com.vyro.app.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.StringJoiner;

@Component
public class AuditoriaInterceptor implements HandlerInterceptor {

    private final AuditoriaService auditoriaService;

    public AuditoriaInterceptor(AuditoriaService auditoriaService) {
        this.auditoriaService = auditoriaService;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        if (!"POST".equalsIgnoreCase(request.getMethod()) || ex != null || response.getStatus() >= 400) {
            return;
        }

        String uri = request.getRequestURI();
        if (uri.startsWith("/login") || uri.startsWith("/logout")
                || uri.startsWith("/usuarios") || uri.startsWith("/asistente")) {
            return;
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String usuario = (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName()))
                ? auth.getName() : null;

        String[] partes = uri.replaceFirst("^/", "").split("/");
        String modulo = partes.length > 0 ? mapearModulo(partes[0]) : "SISTEMA";
        String accion = partes.length > 1 ? partes[partes.length - 1].toUpperCase().replace("-", "_") : "REGISTRAR";
        String idRegistro = extraerIdEnRuta(partes);

        String resumen = resumirParametros(request.getParameterMap());
        auditoriaService.registrar(usuario, modulo, accion, partes.length > 0 ? partes[0] : null,
                idRegistro, null, resumen, request.getRemoteAddr());
    }

    private String mapearModulo(String segmento) {
        return switch (segmento) {
            case "catalogo" -> "ZAPATILLAS_STOCK";
            case "clientes" -> "CLIENTES";
            case "pedidos" -> "PEDIDOS";
            case "ventas" -> "VENTAS";
            case "cobranzas" -> "COBRANZAS";
            case "materiales" -> "MATERIALES";
            case "compras" -> "COMPRAS";
            case "fichas" -> "COSTEO_PAR";
            case "produccion" -> "PRODUCCION";
            case "trabajadores" -> "TRABAJADORES";
            case "pagos-trabajadores" -> "DESTAJO_PAGOS";
            case "metas" -> "METAS";
            default -> segmento.toUpperCase();
        };
    }

    private String extraerIdEnRuta(String[] partes) {
        for (String p : partes) {
            if (p.matches("\\d+")) {
                return p;
            }
        }
        return null;
    }

    private String resumirParametros(Map<String, String[]> params) {
        StringJoiner sj = new StringJoiner(" | ");
        for (Map.Entry<String, String[]> entry : params.entrySet()) {
            String key = entry.getKey();
            if ("_csrf".equals(key) || key.toLowerCase().contains("password")) {
                continue;
            }
            String[] vals = entry.getValue();
            if (vals != null && vals.length > 0 && !vals[0].isBlank()) {
                String valor = vals.length == 1 ? vals[0] : vals.length + " ítems";
                sj.add(key + "=" + valor);
            }
        }
        String res = sj.toString();
        return res.length() > 380 ? res.substring(0, 380) + "..." : res;
    }
}