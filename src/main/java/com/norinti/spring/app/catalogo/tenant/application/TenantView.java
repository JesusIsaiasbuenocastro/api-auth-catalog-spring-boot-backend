package com.norinti.spring.app.catalogo.tenant.application;

import java.time.Instant;

/** Vista pública de un tenant para el resto de módulos y para la API (los demás módulos NO ven TenantEntity). */
public record TenantView(Long id, String code, String name, boolean enabled, Instant createdAt) {
}
