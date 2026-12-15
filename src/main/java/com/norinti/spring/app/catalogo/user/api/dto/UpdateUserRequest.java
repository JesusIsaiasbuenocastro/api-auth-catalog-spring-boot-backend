package com.norinti.spring.app.catalogo.user.api.dto;

import com.norinti.spring.app.catalogo.security.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** PATCH: solo se modifican los campos enviados (los null se ignoran). */
public record UpdateUserRequest(
        @Email(message = "El correo no es válido.") @Size(max = 254) String email,
        @Size(max = 120) String fullName,
        Long tenantId,
        Role role,
        Boolean enabled,
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres.") String password) {
}
