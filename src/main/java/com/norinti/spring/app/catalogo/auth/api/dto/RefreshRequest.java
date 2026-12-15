package com.norinti.spring.app.catalogo.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshRequest(
        @NotBlank(message = "El refresh token es obligatorio.")
        @Size(max = 200, message = "El refresh token no es válido.") String refreshToken) {
}
