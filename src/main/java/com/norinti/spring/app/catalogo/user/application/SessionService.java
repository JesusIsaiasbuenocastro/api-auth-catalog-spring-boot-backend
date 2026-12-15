package com.norinti.spring.app.catalogo.user.application;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.norinti.spring.app.catalogo.security.AuthenticatedUser;
import com.norinti.spring.app.catalogo.shared.exception.ApiException;
import com.norinti.spring.app.catalogo.tenant.application.TenantService;
import com.norinti.spring.app.catalogo.tenant.application.TenantView;
import com.norinti.spring.app.catalogo.user.domain.User;
import com.norinti.spring.app.catalogo.user.domain.UserRepository;

/**
 * Valida que la sesión que describe el JWT siga siendo cierta HOY en la base de datos.
 * El filtro JWT solo comprueba firma y expiración (barato, sin BD). Esto añade lo que el token no puede saber:
 * que el usuario no fue deshabilitado, que no lo movieron de cliente y que el cliente no fue suspendido.
 * Se usa en GET /auth/session y antes de cualquier ESCRITURA sensible (guardar la configuración del sitio).
 */
@Service
public class SessionService {

    private final UserRepository users;
    private final TenantService tenants;

    public SessionService(UserRepository users, TenantService tenants) {
        this.users = users;
        this.tenants = tenants;
    }

    @Transactional(readOnly = true)
    public SessionInfo validate(AuthenticatedUser principal) {
        User user = users.findById(principal.id())
                .filter(User::isEnabled)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_INVALID",
                        "Tu sesión ya no es válida. Inicia sesión de nuevo."));

        if (!user.getTenantId().equals(principal.tenantId())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_STALE",
                    "Tu sesión cambió (cambio de cliente). Inicia sesión de nuevo.");
        }

        TenantView tenant = tenants.getById(user.getTenantId());
        if (!tenant.enabled()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_DISABLED",
                    "La cuenta de tu empresa está deshabilitada. Contacta a Norinti.");
        }
        return new SessionInfo(user, tenant);
    }
}
