package com.norinti.spring.app.catalogo.auth.api.dto;

import com.norinti.spring.app.catalogo.tenant.application.TenantView;
import com.norinti.spring.app.catalogo.user.api.dto.UserResponse;

/**
 * token = access token (JWT, vida corta, va en "Authorization: Bearer").
 * refreshToken = credencial de larga vida SOLO para pedir un access token nuevo en POST /auth/refresh.
 * Incluye el usuario y su cliente (tenant) para que el front pinte el encabezado sin pedir más datos.
 */
public record LoginResponse(String token, String tokenType, long expiresInSeconds,
                            String refreshToken, long refreshExpiresInSeconds,
                            UserResponse user, TenantView tenant) {
}
