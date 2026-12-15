package com.norinti.spring.app.catalogo.security;

/**
 * Identidad del usuario autenticado, reconstruida a partir del JWT (sin consultar la BD).
 * tenantId es el cliente (empresa) al que pertenece: TODA consulta de catálogo se acota con este valor,
 * que sale del token firmado y nunca de parámetros que envíe el cliente.
 * Se inyecta en los controladores con @AuthenticationPrincipal.
 */
public record AuthenticatedUser(Long id, Long tenantId, String username, Role role) {
}
