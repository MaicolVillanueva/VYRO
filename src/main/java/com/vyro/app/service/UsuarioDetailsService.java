package com.vyro.app.service;

import com.vyro.app.entity.Usuario;
import com.vyro.app.repository.UsuarioRepository;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
public class UsuarioDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;

    public UsuarioDetailsService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String identificador) throws UsernameNotFoundException {
        Usuario u = usuarioRepository.findByNombreUsuarioOrCorreo(identificador, identificador)
                .orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas"));

        return User.builder()
                .username(u.getNombreUsuario())
                .password(u.getPasswordHash())
                .roles(u.getRol().getNombre())
                .disabled(!Boolean.TRUE.equals(u.getEstado()))
                .build();
    }
}