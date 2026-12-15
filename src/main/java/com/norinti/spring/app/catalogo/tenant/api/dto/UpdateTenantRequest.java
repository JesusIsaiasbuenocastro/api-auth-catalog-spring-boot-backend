package com.norinti.spring.app.catalogo.tenant.api.dto;

import jakarta.validation.constraints.Size;

/** PATCH: los campos null no se modifican. enabled=false suspende al cliente. */
public record UpdateTenantRequest(
        @Size(min = 2, max = 150, message = "El nombre debe tener entre 2 y 150 caracteres.") String name,
        Boolean enabled) {
}
