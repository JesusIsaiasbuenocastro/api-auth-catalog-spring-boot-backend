package com.norinti.spring.app.catalogo.user.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.norinti.spring.app.catalogo.security.Role;
import com.norinti.spring.app.catalogo.tenant.application.TenantService;
import com.norinti.spring.app.catalogo.tenant.application.TenantView;

/**
 * Crea el primer administrador al arrancar si (y solo si) no existe ninguno y se definieron
 * ADMIN_USERNAME / ADMIN_PASSWORD / ADMIN_EMAIL. El admin pertenece al tenant interno de Norinti
 * (ADMIN_TENANT_CODE, por defecto "norinti"), que también se crea si no existe.
 * Resuelve el "huevo y la gallina": alguien tiene que poder crear al primer ADMIN y a los clientes.
 * Después del primer arranque se pueden borrar esas variables.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final UserService userService;
    private final TenantService tenantService;
    private final String username;
    private final String password;
    private final String email;
    private final String tenantCode;
    private final String tenantName;

    public AdminBootstrapRunner(UserService userService,
                                TenantService tenantService,
                                @Value("${app.bootstrap-admin.username:}") String username,
                                @Value("${app.bootstrap-admin.password:}") String password,
                                @Value("${app.bootstrap-admin.email:}") String email,
                                @Value("${app.bootstrap-admin.tenant-code:norinti}") String tenantCode,
                                @Value("${app.bootstrap-admin.tenant-name:Norinti}") String tenantName) {
        this.userService = userService;
        this.tenantService = tenantService;
        this.username = username;
        this.password = password;
        this.email = email;
        this.tenantCode = tenantCode;
        this.tenantName = tenantName;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank() || password.isBlank() || email.isBlank()) {
            log.info("Bootstrap de administrador deshabilitado (faltan ADMIN_USERNAME/ADMIN_PASSWORD/ADMIN_EMAIL).");
            return;
        }
        if (userService.existsAdmin()) {
            log.info("Ya existe un administrador; no se crea otro.");
            return;
        }
        if (password.length() < 8) {
            log.error("ADMIN_PASSWORD debe tener al menos 8 caracteres; no se creó el administrador.");
            return;
        }
        TenantView tenant = tenantService.findByCode(tenantCode)
                .orElseGet(() -> tenantService.create(tenantCode, tenantName));
        userService.create(new CreateUserCommand(username, password, email, "Administrador", tenant.id(), Role.ADMIN));
        log.warn("Administrador inicial '{}' creado en el tenant '{}'. Cambia su contraseña y elimina las variables ADMIN_*.",
                username, tenant.code());
    }
}
