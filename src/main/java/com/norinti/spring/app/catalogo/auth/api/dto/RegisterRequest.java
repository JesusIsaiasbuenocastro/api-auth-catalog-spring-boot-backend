package com.norinti.spring.app.catalogo.auth.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Auto-registro (solo si REGISTRATION_ENABLED=true). Crea un NUEVO cliente (tenant) con el nombre del negocio
 * y a este usuario como su primer usuario. Deliberadamente NO acepta rol ni tenantId: nadie puede
 * unirse a un cliente existente ni elegir ser admin.
 */
public record RegisterRequest(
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

        @NotBlank(message = "El nombre del negocio es obligatorio.")
        @Size(min = 2, max = 150, message = "El nombre del negocio debe tener entre 2 y 150 caracteres.")
        String businessName) {
}
