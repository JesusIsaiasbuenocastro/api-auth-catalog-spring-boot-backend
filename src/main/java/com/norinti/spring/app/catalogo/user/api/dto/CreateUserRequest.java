package com.norinti.spring.app.catalogo.user.api.dto;

import com.norinti.spring.app.catalogo.security.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Alta de usuario por un ADMIN: debe indicar a qué cliente (tenantId) pertenece y puede elegir el rol. */
public record CreateUserRequest(
        @NotBlank(message = "El usuario es obligatorio.")
        @Size(min = 3, max = 50, message = "El usuario debe tener entre 3 y 50 caracteres.")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "Solo se permiten letras, números, punto, guion y guion bajo.")
        String username,

        @NotBlank(message = "La contraseña es obligatoria.")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres.")
        String password,

        @NotBlank(message = "El correo es obligatorio.")
        @Email(message = "El correo no es válido.")
        @Size(max = 254)
        String email,

        @Size(max = 120) String fullName,
        @NotNull(message = "El cliente (tenantId) es obligatorio.") Long tenantId,
        Role role) {
}
