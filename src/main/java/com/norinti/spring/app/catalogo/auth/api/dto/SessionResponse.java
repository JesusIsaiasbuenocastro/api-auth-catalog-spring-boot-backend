package com.norinti.spring.app.catalogo.auth.api.dto;

import com.norinti.spring.app.catalogo.tenant.application.TenantView;
import com.norinti.spring.app.catalogo.user.api.dto.UserResponse;

/** Respuesta de GET /auth/session: la sesión es válida y esto es lo que la base de datos dice de ella HOY. */
public record SessionResponse(boolean valid, UserResponse user, TenantView tenant) {
}
