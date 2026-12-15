package com.norinti.spring.app.catalogo.auth.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;

/**
 * security.refresh.*
 * expirationDays: vigencia de cada refresh token (se renueva en cada uso: sesión "deslizante").
 * maxLifetimeDays: tope ABSOLUTO de una sesión; pasado ese tiempo hay que iniciar sesión otra vez aunque se use a diario.
 * reuseGraceSeconds: tolerancia para dos pestañas que refrescan casi a la vez (ver RefreshTokenService.rotate).
 */
@Validated
@ConfigurationProperties(prefix = "security.refresh")
public record RefreshProperties(
        @Min(1) @DefaultValue("14") long expirationDays,
        @Min(1) @DefaultValue("30") long maxLifetimeDays,
        @Min(0) @DefaultValue("10") long reuseGraceSeconds) {
}
