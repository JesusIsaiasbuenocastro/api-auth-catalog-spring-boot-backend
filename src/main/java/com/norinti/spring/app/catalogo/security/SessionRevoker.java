package com.norinti.spring.app.catalogo.security;

/**
 * Puerto para invalidar sesiones (refresh tokens). Vive en el "kernel" de seguridad para que los módulos
 * user y tenant puedan pedir "cierra todas las sesiones de esto" sin depender del módulo auth (que los usa a ellos).
 * Lo implementa auth.application.RefreshTokenService.
 */
public interface SessionRevoker {

    /** Cierra todas las sesiones de un usuario (se llama al deshabilitarlo, cambiarle rol/contraseña/cliente). */
    void revokeAllForUser(Long userId);

    /** Cierra todas las sesiones de todos los usuarios de un cliente (se llama al suspender al cliente). */
    void revokeAllForTenant(Long tenantId);
}
