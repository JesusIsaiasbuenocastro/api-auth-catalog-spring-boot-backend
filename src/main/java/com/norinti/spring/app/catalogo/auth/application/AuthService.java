package com.norinti.spring.app.catalogo.auth.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.norinti.spring.app.catalogo.auth.api.dto.LoginRequest;
import com.norinti.spring.app.catalogo.auth.api.dto.LoginResponse;
import com.norinti.spring.app.catalogo.auth.api.dto.RegisterRequest;
import com.norinti.spring.app.catalogo.auth.api.dto.SessionResponse;
import com.norinti.spring.app.catalogo.auth.application.RefreshTokenService.Issued;
import com.norinti.spring.app.catalogo.auth.application.RefreshTokenService.Rotated;
import com.norinti.spring.app.catalogo.security.AuthenticatedUser;
import com.norinti.spring.app.catalogo.security.JwtService;
import com.norinti.spring.app.catalogo.security.Role;
import com.norinti.spring.app.catalogo.shared.exception.ApiException;
import com.norinti.spring.app.catalogo.shared.exception.InvalidCredentialsException;
import com.norinti.spring.app.catalogo.shared.exception.ResourceNotFoundException;
import com.norinti.spring.app.catalogo.tenant.application.TenantService;
import com.norinti.spring.app.catalogo.tenant.application.TenantView;
import com.norinti.spring.app.catalogo.user.api.dto.UserResponse;
import com.norinti.spring.app.catalogo.user.application.CreateUserCommand;
import com.norinti.spring.app.catalogo.user.application.SessionInfo;
import com.norinti.spring.app.catalogo.user.application.SessionService;
import com.norinti.spring.app.catalogo.user.application.UserService;
import com.norinti.spring.app.catalogo.user.domain.User;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserService userService;
    private final TenantService tenantService;
    private final SessionService sessionService;
    private final RefreshTokenService refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final boolean registrationEnabled;
    /** Hash descartable: se compara contra él cuando el usuario no existe para que el tiempo de respuesta sea parecido. */
    private final String dummyHash;

    public AuthService(UserService userService, TenantService tenantService, SessionService sessionService,
                       RefreshTokenService refreshTokens, PasswordEncoder passwordEncoder, JwtService jwtService,
                       @Value("${app.registration.enabled:false}") boolean registrationEnabled) {
        this.userService = userService;
        this.tenantService = tenantService;
        this.sessionService = sessionService;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.registrationEnabled = registrationEnabled;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    public LoginResponse login(LoginRequest request, String tenantCode) {

        if(tenantCode.isEmpty()){
            throw new ApiException(HttpStatus.FORBIDDEN, "NO_TENANT_CODE", "Required header 'X-Tenant-Code' is not present.");
        }

        User user = userService.findByUsername(request.username()).orElse(null);

        // Mismo mensaje y mismo costo (BCrypt) exista o no el usuario: evita enumerar cuentas.
        String hashToCheck = user != null ? user.getPassword() : dummyHash;
        boolean matches = passwordEncoder.matches(request.password(), hashToCheck);
        if (user == null || !matches) {
            log.warn("Login fallido para username='{}'", sanitize(request.username()));
            throw new InvalidCredentialsException();
        }
        if (!user.isEnabled()) {
            log.warn("Login rechazado: cuenta deshabilitada id={}", user.getId());
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "Tu cuenta está deshabilitada. Contacta al administrador.");
        }

        // Cliente suspendido = ninguno de sus usuarios puede iniciar sesión
        TenantView tenant = tenantService.getById(user.getTenantId());
        if (!tenant.enabled()) {
            log.warn("Login rechazado: tenant deshabilitado id={} user={}", tenant.id(), user.getId());
            throw tenantDisabled();
        }

        //Validacion del tenenat pertenezca al mismo usuario
        if(!tenant.code().equals(tenantCode) ){
            log.warn("El username='{}' no pertenece a este tenant", sanitize(request.username()));
            throw new InvalidCredentialsException();

        }

        Issued refresh = refreshTokens.issueNewFamily(user.getId(), user.getTenantId());
        log.info("Login exitoso id={} tenant={}", user.getId(), user.getTenantId());
        return buildSession(user, tenant, refresh);
    }

    /**
     * Canjea un refresh token por un access token nuevo (y un refresh token nuevo: rotación).
     * Siempre vuelve a leer al usuario y al cliente de la BD: aquí es donde un usuario deshabilitado, un cambio de
     * rol o un cliente suspendido surten efecto, aunque el access token anterior siguiera vigente.
     */
    public LoginResponse refresh(String presentedRefreshToken) {
        Rotated rotated = refreshTokens.rotate(presentedRefreshToken);

        User user;
        try {
            user = userService.getById(rotated.userId());
        } catch (ResourceNotFoundException e) {
            refreshTokens.revokeFamily(rotated.familyId());
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "El refresh token no es válido.");
        }
        if (!user.isEnabled()) {
            refreshTokens.revokeFamily(rotated.familyId());
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "Tu cuenta está deshabilitada. Contacta al administrador.");
        }
        TenantView tenant = tenantService.getById(user.getTenantId());
        if (!tenant.enabled()) {
            refreshTokens.revokeFamily(rotated.familyId());
            throw tenantDisabled();
        }
        return buildSession(user, tenant, rotated.next());
    }

    /** Cierra la sesión a la que pertenece el refresh token (idempotente). */
    public void logout(String presentedRefreshToken) {
        refreshTokens.revokeFamilyOf(presentedRefreshToken);
    }

    /** Cierra TODAS las sesiones del usuario autenticado (todos sus dispositivos). */
    public void logoutAll(AuthenticatedUser principal) {
        refreshTokens.revokeAllForUser(principal.id());
    }

    /** Valida el JWT contra la BD (usuario habilitado, mismo cliente, cliente activo) y devuelve la sesión vigente. */
    public SessionResponse session(AuthenticatedUser principal) {
        SessionInfo info = sessionService.validate(principal);
        return new SessionResponse(true, UserResponse.from(info.user()), info.tenant());
    }

    /** @Transactional: si el usuario no se puede crear (p. ej. username repetido) tampoco queda el tenant huérfano. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (!registrationEnabled) {
            throw new ApiException(HttpStatus.FORBIDDEN, "REGISTRATION_DISABLED",
                    "El registro público está deshabilitado. Solicita tu cuenta a un administrador.");
        }
        TenantView tenant = tenantService.createFromName(request.businessName());
        User created = userService.create(new CreateUserCommand(
                request.username(), request.password(), request.email(), request.fullName(), tenant.id(), Role.USER));
        return UserResponse.from(created);
    }

    private LoginResponse buildSession(User user, TenantView tenant, Issued refresh) {
        String access = jwtService.generateToken(user.getId(), user.getTenantId(), user.getUsername(), user.getRole());
        return new LoginResponse(access, "Bearer", jwtService.expirationSeconds(),
                refresh.token(), refresh.expiresInSeconds(), UserResponse.from(user), tenant);
    }

    private static ApiException tenantDisabled() {
        return new ApiException(HttpStatus.FORBIDDEN, "TENANT_DISABLED",
                "La cuenta de tu empresa está deshabilitada. Contacta a Norinti.");
    }

    /** Evita inyección de saltos de línea en logs a partir de input del usuario. */
    private static String sanitize(String value) {
        if (value == null) {
            return "";
        }
        String clean = value.replaceAll("[\\r\\n\\t]", "_");
        return clean.length() > 50 ? clean.substring(0, 50) : clean;
    }
}
