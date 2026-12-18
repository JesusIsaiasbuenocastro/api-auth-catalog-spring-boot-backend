package com.norinti.spring.app.catalogo.user.api;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.norinti.spring.app.catalogo.security.AuthenticatedUser;
import com.norinti.spring.app.catalogo.shared.web.PageResponse;
import com.norinti.spring.app.catalogo.user.api.dto.CreateUserRequest;
import com.norinti.spring.app.catalogo.user.api.dto.UpdateUserRequest;
import com.norinti.spring.app.catalogo.user.api.dto.UserResponse;
import com.norinti.spring.app.catalogo.user.application.CreateUserCommand;
import com.norinti.spring.app.catalogo.user.application.UpdateUserCommand;
import com.norinti.spring.app.catalogo.user.application.UserService;

import jakarta.validation.Valid;

/**
 * Administración de usuarios. Todo es solo-ADMIN excepto GET /me.
 * (El registro público y el login viven en AuthController.)
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /** Perfil del usuario autenticado (cualquier rol). Útil para que el front sepa quién es y qué rol tiene. */
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser current) {
        return UserResponse.from(userService.getById(current.id()));
    }

    /** Listado de usuarios de todos los clientes; filtra con ?tenantId=. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<UserResponse> list(@RequestParam(required = false) String tenantCode,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id"));
        return PageResponse.from(userService.findAll(tenantCode, pageable).map(UserResponse::from));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse get(@PathVariable Long id) {
        return UserResponse.from(userService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody CreateUserRequest request) {
        var command = new CreateUserCommand(request.username(), request.password(), request.email(),
                request.fullName(), request.tenantId(), request.role());
        return UserResponse.from(userService.create(command));
    }

    /** Actualización parcial de datos del usuario (rol, estado, correo, nombre, tenant, reset de contraseña). */
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse update(@PathVariable Long id,
                               @Valid @RequestBody UpdateUserRequest request,
                               @AuthenticationPrincipal AuthenticatedUser current) {
        var command = new UpdateUserCommand(request.email(), request.fullName(), request.tenantId(),
                request.role(), request.enabled(), request.password());
        return UserResponse.from(userService.update(id, command, current.id()));
    }

    /** Baja lógica: deshabilita la cuenta. Para reactivarla: PATCH {"enabled": true}. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser current) {
        userService.disable(id, current.id());
    }
}
