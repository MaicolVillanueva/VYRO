package com.vyro.app.controller;

import com.vyro.app.service.AuditoriaService;
import com.vyro.app.service.UsuarioAdminService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class UsuarioAdminController {

    private final UsuarioAdminService usuarioAdminService;
    private final AuditoriaService auditoriaService;

    public UsuarioAdminController(UsuarioAdminService usuarioAdminService,
                                  AuditoriaService auditoriaService) {
        this.usuarioAdminService = usuarioAdminService;
        this.auditoriaService = auditoriaService;
    }

    @GetMapping("/usuarios")
    public String verUsuarios(@RequestParam(defaultValue = "usuarios") String tab, Model model) {
        var usuarios = usuarioAdminService.listarUsuarios();
        long activos = usuarios.stream().filter(u -> Boolean.TRUE.equals(u.getEstado())).count();
        var eventos = auditoriaService.listarUltimosEventos();

        model.addAttribute("tabActiva", tab);
        model.addAttribute("usuarios", usuarios);
        model.addAttribute("totalActivos", activos);
        model.addAttribute("roles", usuarioAdminService.listarRoles());
        model.addAttribute("conteoRoles", usuarioAdminService.contarUsuariosPorRol());
        model.addAttribute("eventosAuditoria", eventos);
        return "usuarios";
    }

    @PostMapping("/usuarios/guardar")
    public String guardarUsuario(@RequestParam(required = false) Integer idUsuario,
                                 @RequestParam Integer idRol,
                                 @RequestParam String nombres,
                                 @RequestParam String apellidos,
                                 @RequestParam String correo,
                                 @RequestParam String nombreUsuario,
                                 @RequestParam(required = false) String password,
                                 Authentication auth,
                                 HttpServletRequest req,
                                 RedirectAttributes ra) {
        try {
            usuarioAdminService.guardarUsuario(idUsuario, idRol, nombres, apellidos,
                    correo, nombreUsuario, password, auth.getName(), req.getRemoteAddr());
            ra.addFlashAttribute("exito", idUsuario == null
                    ? "Usuario creado correctamente."
                    : "Datos del usuario actualizados.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/usuarios?tab=usuarios";
    }

    @PostMapping("/usuarios/{id}/estado")
    public String cambiarEstado(@PathVariable Integer id,
                                Authentication auth,
                                HttpServletRequest req,
                                RedirectAttributes ra) {
        try {
            usuarioAdminService.cambiarEstadoUsuario(id, auth.getName(), req.getRemoteAddr());
            ra.addFlashAttribute("exito", "Estado del usuario actualizado.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/usuarios?tab=usuarios";
    }

    @PostMapping("/usuarios/password")
    public String cambiarPassword(@RequestParam Integer idUsuario,
                                  @RequestParam String nuevaPassword,
                                  Authentication auth,
                                  HttpServletRequest req,
                                  RedirectAttributes ra) {
        try {
            usuarioAdminService.cambiarPassword(idUsuario, nuevaPassword, auth.getName(), req.getRemoteAddr());
            ra.addFlashAttribute("exito", "Contraseña actualizada correctamente.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/usuarios?tab=usuarios";
    }

    @PostMapping("/usuarios/roles/descripcion")
    public String actualizarRol(@RequestParam Integer idRol,
                                @RequestParam(required = false) String descripcion,
                                Authentication auth,
                                HttpServletRequest req,
                                RedirectAttributes ra) {
        try {
            usuarioAdminService.actualizarDescripcionRol(idRol, descripcion, auth.getName(), req.getRemoteAddr());
            ra.addFlashAttribute("exito", "Descripción del rol actualizada.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/usuarios?tab=roles";
    }

    @GetMapping("/acceso-denegado")
    public String accesoDenegado() {
        return "acceso_denegado";
    }
}