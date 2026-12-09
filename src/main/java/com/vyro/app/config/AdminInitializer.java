package com.vyro.app.config;

import com.vyro.app.entity.Rol;
import com.vyro.app.entity.Usuario;
import com.vyro.app.repository.RolRepository;
import com.vyro.app.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

@Configuration
public class AdminInitializer {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);
    private static final String DEFAULT_DEV_PASSWORD = "admin123";

    private final String username;
    private final String email;
    private final String password;
    private final boolean prod;

    public AdminInitializer(@Value("${app.admin.username:admin}") String username,
                            @Value("${app.admin.email:admin@vyro.local}") String email,
                            @Value("${app.admin.password:}") String password,
                            Environment environment) {
        this.username = username;
        this.email = email;
        this.password = password;
        this.prod = environment.acceptsProfiles(Profiles.of("prod"));
    }

    @Bean
    CommandLineRunner crearAdminInicial(RolRepository rolRepo,
                                        UsuarioRepository usuarioRepo,
                                        PasswordEncoder encoder) {
        return args -> {
            if (prod && DEFAULT_DEV_PASSWORD.equals(password)) {
                throw new IllegalStateException("ADMIN_PASSWORD no puede ser la contrasena de desarrollo en produccion.");
            }

            Optional<Usuario> existente = usuarioRepo.findByNombreUsuarioIgnoreCase(username);

            if (existente.isPresent()) {
                Usuario admin = existente.get();
                boolean hashInvalido = admin.getPasswordHash() == null
                        || !admin.getPasswordHash().startsWith("$2");
                boolean usaPasswordPorDefecto = !hashInvalido
                        && encoder.matches(DEFAULT_DEV_PASSWORD, admin.getPasswordHash());

                if (tienePasswordConfigurada()
                        && (hashInvalido || (usaPasswordPorDefecto && !DEFAULT_DEV_PASSWORD.equals(password)))) {
                    admin.setPasswordHash(encoder.encode(password));
                    admin.setEstado(true);
                    usuarioRepo.save(admin);
                    log.warn("Se actualizo la contrasena del usuario '{}' usando ADMIN_PASSWORD.", username);
                } else if (hashInvalido) {
                    String mensaje = "El usuario '" + username + "' tiene un hash de contrasena invalido. "
                            + "Define ADMIN_PASSWORD y reinicia la aplicacion.";
                    if (prod) {
                        throw new IllegalStateException(mensaje);
                    }
                    log.error(mensaje);
                } else if (usaPasswordPorDefecto) {
                    log.warn("El usuario '{}' usa la contrasena por defecto. "
                            + "Define ADMIN_PASSWORD para cambiarla antes de produccion.", username);
                }
                return;
            }

            if (!tienePasswordConfigurada()) {
                String mensaje = "No existe el usuario '" + username + "' y ADMIN_PASSWORD esta vacio.";
                if (prod) {
                    throw new IllegalStateException(mensaje
                            + " En produccion es obligatorio definir ADMIN_PASSWORD.");
                }
                log.warn(mensaje + " No se creo el administrador inicial.");
                return;
            }

            if (password.length() < 10) {
                log.warn("ADMIN_PASSWORD tiene menos de 10 caracteres; usa una contrasena mas fuerte.");
            }

            Rol rolAdmin = rolRepo.findByNombre("ADMINISTRADOR")
                    .orElseThrow(() -> new IllegalStateException("Falta el rol ADMINISTRADOR en la BD"));

            Usuario admin = new Usuario();
            admin.setRol(rolAdmin);
            admin.setNombres("Administrador");
            admin.setApellidos("VYRO");
            admin.setCorreo(email);
            admin.setNombreUsuario(username);
            admin.setPasswordHash(encoder.encode(password));
            admin.setEstado(true);
            usuarioRepo.save(admin);
            log.info("Usuario administrador inicial '{}' creado.", username);
        };
    }

    private boolean tienePasswordConfigurada() {
        return password != null && !password.isBlank();
    }
}
