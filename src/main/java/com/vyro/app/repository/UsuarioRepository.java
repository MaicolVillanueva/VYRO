package com.vyro.app.repository;

import com.vyro.app.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {
    Optional<Usuario> findByNombreUsuarioOrCorreo(String nombreUsuario, String correo);
    boolean existsByNombreUsuario(String nombreUsuario);
    List<Usuario> findAllByOrderByEstadoDescNombresAsc();
    Optional<Usuario> findByNombreUsuarioIgnoreCase(String nombreUsuario);
    Optional<Usuario> findByCorreoIgnoreCase(String correo);
    long countByRolNombreAndEstadoTrue(String nombreRol);
}