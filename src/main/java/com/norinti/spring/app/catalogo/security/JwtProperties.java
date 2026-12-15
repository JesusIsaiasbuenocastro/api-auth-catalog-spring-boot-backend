package com.norinti.spring.app.catalogo.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * security.jwt.* — el secreto NO tiene valor por defecto: si falta JWT_SECRET la app no arranca.
 * Generar uno con: openssl rand -base64 48
 */
@Validated
@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(
        @NotBlank String secret,
        @Min(1) @DefaultValue("60") long expirationMinutes,
        @NotBlank @DefaultValue("norinti-catalogo") String issuer) {
}
