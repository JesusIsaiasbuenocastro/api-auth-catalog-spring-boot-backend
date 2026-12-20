package com.norinti.spring.app.catalogo.auth.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.norinti.spring.app.catalogo.auth.api.dto.LoginRequest;
import com.norinti.spring.app.catalogo.auth.api.dto.LoginResponse;
import com.norinti.spring.app.catalogo.auth.api.dto.RefreshRequest;
import com.norinti.spring.app.catalogo.auth.api.dto.RegisterRequest;
import com.norinti.spring.app.catalogo.auth.api.dto.SessionResponse;
import com.norinti.spring.app.catalogo.auth.application.AuthService;
import com.norinti.spring.app.catalogo.security.AuthenticatedUser;
import com.norinti.spring.app.catalogo.user.api.dto.UserResponse;

import jakarta.validation.Valid;

/**
 * Públicos (permitAll en SecurityConfig): login, register, refresh y logout.
 * refresh y logout NO exigen access token: justamente se usan cuando el access token ya venció.
 * Autenticados: session y logout-all.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request,
                                @RequestHeader("X-Tenant-Code") String tenantCode
    ) {
        return authService.login(request, tenantCode);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /** Canjea el refresh token por un access token nuevo. El refresh token anterior queda inutilizable (rotación). */
    @PostMapping("/refresh")
    public LoginResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    /** Cierra esta sesión (este dispositivo). Siempre 204, exista o no el token. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request.refreshToken());
    }

    /** Cierra todas las sesiones del usuario (todos sus dispositivos). */
    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(@AuthenticationPrincipal AuthenticatedUser user) {
        authService.logoutAll(user);
    }

    /**
     * Valida el JWT y el tenant contra la base de datos. Úsalo al abrir el front para saber si la sesión sigue
     * viva (401 SESSION_INVALID / SESSION_STALE, 403 TENANT_DISABLED) y para obtener usuario + cliente vigentes.
     */
    @GetMapping("/session")
    public SessionResponse session(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.session(user);
    }
}
