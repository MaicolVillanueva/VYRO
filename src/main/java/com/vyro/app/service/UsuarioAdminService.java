package com.vyro.app.service;

import com.vyro.app.entity.Rol;
import com.vyro.app.entity.Usuario;
import com.vyro.app.repository.RolRepository;
import com.vyro.app.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class UsuarioAdminService {

    private final UsuarioRepository usuarioRepo;
    private final RolRepository rolRepo;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoriaService;

    public UsuarioAdminService(UsuarioRepository usuarioRepo,
                               RolRepository rolRepo,
                               PasswordEncoder passwordEncoder,
                               AuditoriaService auditoriaService) {
        this.usuarioRepo = usuarioRepo;
        this.rolRepo = rolRepo;
        this.passwordEncoder = passwordEncoder;
        this.auditoriaService = auditoriaService;
    }

    public List<Usuario> listarUsuarios() {
        return usuarioRepo.findAllByOrderByEstadoDescNombresAsc();
    }

    public List<Rol> listarRoles() {
        return rolRepo.findAllByOrderByIdRolAsc();
    }

    public Map<Integer, Long> contarUsuariosPorRol() {
        Map<Integer, Long> conteo = new HashMap<>();
        for (Usuario u : listarUsuarios()) {
            Integer idRol = u.getRol().getIdRol();
            conteo.merge(idRol, 1L, Long::sum);
        }
        return conteo;
    }

    @Transactional
    public void guardarUsuario(Integer idUsuario, Integer idRol, String nombres, String apellidos,
                               String correo, String nombreUsuario, String password,
                               String ejecutor, String ip) {
        String userLimpio = nombreUsuario.trim().toLowerCase();
        String correoLimpio = correo.trim().toLowerCase();

        if (userLimpio.length() < 3) {
            throw new IllegalArgumentException("El nombre de usuario debe tener al menos 3 caracteres.");
        }

        Optional<Usuario> dupUser = usuarioRepo.findByNombreUsuarioIgnoreCase(userLimpio);
        if (dupUser.isPresent() && !dupUser.get().getIdUsuario().equals(idUsuario)) {
            throw new IllegalArgumentException("Ya existe una cuenta con el usuario '" + userLimpio + "'.");
        }

        Optional<Usuario> dupCorreo = usuarioRepo.findByCorreoIgnoreCase(correoLimpio);
        if (dupCorreo.isPresent() && !dupCorreo.get().getIdUsuario().equals(idUsuario)) {
            throw new IllegalArgumentException("Ya existe una cuenta con el correo '" + correoLimpio + "'.");
        }

        Rol rol = rolRepo.findById(idRol)
                .orElseThrow(() -> new IllegalArgumentException("Rol seleccionado no encontrado."));

        boolean esNuevo = (idUsuario == null);
        Usuario usuario;
        String valorAnterior = null;

        if (esNuevo) {
            if (password == null || password.trim().length() < 6) {
                throw new IllegalArgumentException("La contraseña inicial debe tener al menos 6 caracteres.");
            }
            usuario = new Usuario();
            usuario.setEstado(true);
            usuario.setPasswordHash(passwordEncoder.encode(password.trim()));
        } else {
            usuario = usuarioRepo.findById(idUsuario)
                    .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

            // Evitar quedarse sin administradores activos
            if ("ADMINISTRADOR".equals(usuario.getRol().getNombre())
                    && !"ADMINISTRADOR".equals(rol.getNombre())
                    && Boolean.TRUE.equals(usuario.getEstado())
                    && usuarioRepo.countByRolNombreAndEstadoTrue("ADMINISTRADOR") <= 1) {
                throw new IllegalArgumentException("No puedes quitar el rol ADMINISTRADOR al único administrador activo.");
            }

            valorAnterior = usuario.getNombreUsuario() + " | Rol: " + usuario.getRol().getNombre()
                    + " | Correo: " + usuario.getCorreo();

            if (password != null && !password.isBlank()) {
                if (password.trim().length() < 6) {
                    throw new IllegalArgumentException("La nueva contraseña debe tener al menos 6 caracteres.");
                }
                usuario.setPasswordHash(passwordEncoder.encode(password.trim()));
            }
        }

        usuario.setRol(rol);
        usuario.setNombres(nombres.trim());
        usuario.setApellidos(apellidos.trim());
        usuario.setCorreo(correoLimpio);
        usuario.setNombreUsuario(userLimpio);
        usuario = usuarioRepo.save(usuario);

        String valorNuevo = usuario.getNombreUsuario() + " | Rol: " + rol.getNombre()
                + " | Correo: " + usuario.getCorreo();

        auditoriaService.registrar(
                ejecutor, "SEGURIDAD", esNuevo ? "CREAR_USUARIO" : "EDITAR_USUARIO",
                "usuario", String.valueOf(usuario.getIdUsuario()),
                valorAnterior, valorNuevo, ip
        );
    }

    @Transactional
    public void cambiarEstadoUsuario(Integer idUsuario, String ejecutor, String ip) {
        Usuario u = usuarioRepo.findById(idUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        boolean nuevoEstado = !Boolean.TRUE.equals(u.getEstado());
        if (!nuevoEstado) {
            if (u.getNombreUsuario().equalsIgnoreCase(ejecutor)) {
                throw new IllegalArgumentException("No puedes desactivar tu propia cuenta mientras tienes sesión abierta.");
            }
            if ("ADMINISTRADOR".equals(u.getRol().getNombre())
                    && usuarioRepo.countByRolNombreAndEstadoTrue("ADMINISTRADOR") <= 1) {
                throw new IllegalArgumentException("Debe permanecer al menos un administrador activo en el sistema.");
            }
        }

        String anterior = Boolean.TRUE.equals(u.getEstado()) ? "ACTIVO" : "INACTIVO";
        u.setEstado(nuevoEstado);
        usuarioRepo.save(u);

        auditoriaService.registrar(
                ejecutor, "SEGURIDAD", nuevoEstado ? "ACTIVAR_USUARIO" : "DESACTIVAR_USUARIO",
                "usuario", String.valueOf(u.getIdUsuario()),
                u.getNombreUsuario() + ": " + anterior,
                u.getNombreUsuario() + ": " + (nuevoEstado ? "ACTIVO" : "INACTIVO"),
                ip
        );
    }

    @Transactional
    public void cambiarPassword(Integer idUsuario, String nuevaPassword, String ejecutor, String ip) {
        if (nuevaPassword == null || nuevaPassword.trim().length() < 6) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 6 caracteres.");
        }
        Usuario u = usuarioRepo.findById(idUsuario)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));

        u.setPasswordHash(passwordEncoder.encode(nuevaPassword.trim()));
        usuarioRepo.save(u);

        auditoriaService.registrar(
                ejecutor, "SEGURIDAD", "CAMBIAR_PASSWORD",
                "usuario", String.valueOf(u.getIdUsuario()),
                null, "Contraseña restablecida para " + u.getNombreUsuario(), ip
        );
    }

    @Transactional
    public void actualizarDescripcionRol(Integer idRol, String descripcion, String ejecutor, String ip) {
        Rol rol = rolRepo.findById(idRol)
                .orElseThrow(() -> new IllegalArgumentException("Rol no encontrado."));
        String anterior = rol.getDescripcion();
        rol.setDescripcion(descripcion != null ? descripcion.trim() : "");
        rolRepo.save(rol);

        auditoriaService.registrar(
                ejecutor, "SEGURIDAD", "EDITAR_ROL",
                "rol", String.valueOf(rol.getIdRol()),
                rol.getNombre() + ": " + anterior,
                rol.getNombre() + ": " + rol.getDescripcion(),
                ip
        );
    }
}