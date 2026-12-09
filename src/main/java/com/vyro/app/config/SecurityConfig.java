package com.vyro.app.config;

import com.vyro.app.repository.UsuarioRepository;
import com.vyro.app.service.AuditoriaService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.time.LocalDateTime;

@Configuration
public class SecurityConfig {

    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    public SecurityConfig(UsuarioRepository usuarioRepository, AuditoriaService auditoriaService) {
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationSuccessHandler loginSuccessHandler() {
        return (request, response, authentication) -> {
            String username = authentication.getName();
            usuarioRepository.findByNombreUsuarioOrCorreo(username, username).ifPresent(u -> {
                u.setUltimoAcceso(LocalDateTime.now());
                usuarioRepository.save(u);
            });
            auditoriaService.registrar(username, "SEGURIDAD", "INICIO_SESION",
                    "usuario", null, null, "Ingreso exitoso al sistema", request.getRemoteAddr());
            response.sendRedirect("/dashboard");
        };
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/css/**", "/js/**", "/img/**", "/favicon.ico", "/uploads/**").permitAll()

                // Solo Administrador
                .requestMatchers("/usuarios/**", "/auditoria/**").hasRole("ADMINISTRADOR")

                // Comercial
                .requestMatchers("/clientes/**", "/ventas/**", "/cobranzas/**", "/devoluciones/**").hasAnyRole("ADMINISTRADOR", "VENTAS")
                .requestMatchers(HttpMethod.POST, "/pedidos/**").hasAnyRole("ADMINISTRADOR", "VENTAS")
                .requestMatchers(HttpMethod.GET, "/pedidos/**").hasAnyRole("ADMINISTRADOR", "VENTAS", "PRODUCCION", "ALMACEN")

                // Zapatillas y Stock
                .requestMatchers(HttpMethod.POST, "/catalogo/**").hasAnyRole("ADMINISTRADOR", "ALMACEN")
                .requestMatchers(HttpMethod.GET, "/catalogo/**").hasAnyRole("ADMINISTRADOR", "VENTAS", "PRODUCCION", "ALMACEN")

                // Materiales y Compras
                .requestMatchers(HttpMethod.POST, "/materiales/**").hasAnyRole("ADMINISTRADOR", "ALMACEN")
                .requestMatchers(HttpMethod.GET, "/materiales/**").hasAnyRole("ADMINISTRADOR", "ALMACEN", "PRODUCCION")
                .requestMatchers("/compras/**").hasAnyRole("ADMINISTRADOR", "ALMACEN")

                // Costeo por Par y Producción
                .requestMatchers(HttpMethod.POST, "/fichas/**").hasAnyRole("ADMINISTRADOR", "PRODUCCION")
                .requestMatchers(HttpMethod.GET, "/fichas/**").hasAnyRole("ADMINISTRADOR", "PRODUCCION", "ALMACEN")
                .requestMatchers("/produccion/**").hasAnyRole("ADMINISTRADOR", "PRODUCCION")

                // Personal y Destajo
                .requestMatchers("/trabajadores/**").hasAnyRole("ADMINISTRADOR", "ADMINISTRATIVO")
                .requestMatchers(HttpMethod.POST, "/pagos-trabajadores/trabajo").hasAnyRole("ADMINISTRADOR", "ADMINISTRATIVO", "PRODUCCION")
                .requestMatchers(HttpMethod.POST, "/pagos-trabajadores/**").hasAnyRole("ADMINISTRADOR", "ADMINISTRATIVO")
                .requestMatchers(HttpMethod.GET, "/pagos-trabajadores/**").hasAnyRole("ADMINISTRADOR", "ADMINISTRATIVO", "PRODUCCION")

                // Metas
                .requestMatchers(HttpMethod.POST, "/metas/**").hasRole("ADMINISTRADOR")
                .requestMatchers(HttpMethod.GET, "/metas/**").hasAnyRole("ADMINISTRADOR", "VENTAS")

                // Inicio, Reportes, Asistente IA y Acceso Denegado
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler(loginSuccessHandler())
                .permitAll()
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            )
            .exceptionHandling(ex -> ex
                .accessDeniedPage("/acceso-denegado")
            );
        return http.build();
    }
}