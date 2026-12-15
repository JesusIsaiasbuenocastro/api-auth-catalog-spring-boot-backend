package com.norinti.spring.app.catalogo.user.application;

import com.norinti.spring.app.catalogo.tenant.application.TenantView;
import com.norinti.spring.app.catalogo.user.domain.User;

/** Resultado de validar una sesión: el usuario y el cliente (tenant) vigentes según la base de datos. */
public record SessionInfo(User user, TenantView tenant) {
}
