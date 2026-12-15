package com.norinti.spring.app.catalogo.tenant.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTenantRequest(
        @NotBlank(message = "El código es obligatorio.")
        @Size(min = 2, max = 64, message = "El código debe tener entre 2 y 64 caracteres.")
        @Pattern(
        regexp = "^[A-Za-z0-9]+(?:_[A-Za-z0-9]+)*$",
        message = "Usa solo letras, números y guiones bajos (ej. APP_DECOLORS_PARTY)."
        )String code,

        @NotBlank(message = "El nombre es obligatorio.")
        @Size(min = 2, max = 150, message = "El nombre debe tener entre 2 y 150 caracteres.")
        String name) {
}
