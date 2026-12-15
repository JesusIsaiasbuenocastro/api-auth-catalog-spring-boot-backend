package com.norinti.spring.app.catalogo.user.application;

import com.norinti.spring.app.catalogo.security.Role;

/** Actualización parcial: los campos null NO se modifican. tenantId mueve al usuario a otro cliente. */
public record UpdateUserCommand(String email, String fullName, Long tenantId, Role role,
                                Boolean enabled, String password) {
}
