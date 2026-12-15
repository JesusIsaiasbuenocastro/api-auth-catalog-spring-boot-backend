package com.norinti.spring.app.catalogo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {

        return new OpenAPI()
                .info(new Info()
                        .title("Norinti API")
                        .version("1.0.0")
                        .description("""
                                API REST para la gestión de usuarios,
                                catálogos y configuración de la plataforma Norinti.
                                """)
                        .contact(new Contact()
                                .name("Norinti")
                                .url("https://norinti.com.mx"))
                        .license(new License()
                                .name("Uso privado")
                                .url("https://norinti.com.mx")))

                .components(new Components()
                        .addSecuritySchemes(
                                "bearerAuth",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description(
                                                "Introduce el token JWT obtenido al autenticarte."
                                        )
                        )
                );
    }
}
