package com.norinti.spring.app.catalogo.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.norinti.spring.app.catalogo.shared.logging.RequestLoggingFilter;

@Configuration
@EnableMethodSecurity // habilita @PreAuthorize("hasRole('ADMIN')") en los controladores
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           JwtService jwtService,
                                           RestAuthenticationEntryPoint entryPoint,
                                           RestAccessDeniedHandler accessDeniedHandler) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)            // API stateless con Bearer token: no hay cookies de sesión
            .cors(Customizer.withDefaults())                  // usa el bean corsConfigurationSource
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                .authenticationEntryPoint(entryPoint)
                .accessDeniedHandler(accessDeniedHandler))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()   // preflight CORS (no lleva token)
                .requestMatchers(HttpMethod.GET, "/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/register",
                        "/api/v1/auth/refresh", "/api/v1/auth/logout").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/public/**").permitAll()   // sitios públicos de los clientes (solo lectura)
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/actuator/**").hasRole("ADMIN")
                .requestMatchers("/error").permitAll()
                .requestMatchers("/swagger-ui.html",
                    "/swagger-ui/**",
                    "/v3/api-docs/**"
            ).permitAll()
                .anyRequest().authenticated()                 // lo demás exige JWT; los permisos finos van con @PreAuthorize
            )
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Orígenes permitidos para los front-ends (p. ej. https://mi-front.herokuapp.com).
     * Se configura con CORS_ALLOWED_ORIGINS separado por comas.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins.stream().map(String::trim).filter(s -> !s.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Request-Id", "If-Match","X-Tenant-Code"));
        config.setExposedHeaders(List.of(RequestLoggingFilter.REQUEST_ID_HEADER, "ETag"));
        config.setAllowCredentials(false); // usamos Bearer token, no cookies
        config.setMaxAge(3600L);

        // Lectura pública: cualquier origen (la página pública de cada cliente vive en su propio dominio). Sin credenciales.
        CorsConfiguration publicRead = new CorsConfiguration();
        publicRead.setAllowedOrigins(List.of("*"));
        publicRead.setAllowedMethods(List.of("GET", "HEAD", "OPTIONS"));
        publicRead.setAllowedHeaders(List.of("*"));
        publicRead.setAllowCredentials(false);
        publicRead.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/public/**", publicRead); // primero el patrón específico
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /**
     * La autenticación la hace JwtAuthenticationFilter. Este bean vacío evita que Spring Boot cree
     * el usuario en memoria con contraseña aleatoria que imprime en el log al arrancar.
     */
    @Bean
    public UserDetailsService noUserDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("Autenticación solo por JWT");
        };
    }
}
