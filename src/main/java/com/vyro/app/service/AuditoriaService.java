package com.vyro.app.service;

import com.vyro.app.entity.Auditoria;
import com.vyro.app.entity.Usuario;
import com.vyro.app.repository.AuditoriaRepository;
import com.vyro.app.repository.UsuarioRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditoriaService {

    private final AuditoriaRepository auditoriaRepo;
    private final UsuarioRepository usuarioRepo;

    public AuditoriaService(AuditoriaRepository auditoriaRepo, UsuarioRepository usuarioRepo) {
        this.auditoriaRepo = auditoriaRepo;
        this.usuarioRepo = usuarioRepo;
    }

    public List<Auditoria> listarUltimosEventos() {
        return auditoriaRepo.findTop100ByOrderByFechaDesc();
    }

    public void registrar(String nombreUsuario, String modulo, String accion,
                          String tablaAfectada, String idRegistro,
                          String valorAnterior, String valorNuevo, String ipOrigen) {
        try {
            Usuario usuario = (nombreUsuario != null && !nombreUsuario.isBlank())
                    ? usuarioRepo.findByNombreUsuarioOrCorreo(nombreUsuario, nombreUsuario).orElse(null)
                    : null;

            Auditoria aud = new Auditoria();
            aud.setUsuario(usuario);
            aud.setModulo(modulo != null ? modulo.toUpperCase() : "SISTEMA");
            aud.setAccion(accion != null ? accion.toUpperCase() : "OPERACION");
            aud.setTablaAfectada(tablaAfectada);
            aud.setIdRegistro(idRegistro);
            aud.setValorAnterior(valorAnterior);
            aud.setValorNuevo(valorNuevo);
            aud.setIpOrigen(ipOrigen);
            auditoriaRepo.save(aud);
        } catch (Exception ignored) {
            // La bitácora nunca debe interrumpir una operación del taller
        }
    }
}