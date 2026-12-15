package com.norinti.spring.app.catalogo.user.application;

import com.norinti.spring.app.catalogo.security.Role;

/** tenantId es obligatorio (todo usuario pertenece a un cliente). role es opcional: por defecto USER. */
public record CreateUserCommand(String username, String password, String email, String fullName,
                                Long tenantId, Role role) {
}
