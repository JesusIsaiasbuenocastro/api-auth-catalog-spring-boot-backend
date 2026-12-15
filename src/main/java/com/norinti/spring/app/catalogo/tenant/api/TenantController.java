package com.norinti.spring.app.catalogo.tenant.api;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import com.norinti.spring.app.catalogo.tenant.api.dto.CreateTenantRequest;
import com.norinti.spring.app.catalogo.tenant.api.dto.UpdateTenantRequest;
import com.norinti.spring.app.catalogo.tenant.application.TenantService;
import com.norinti.spring.app.catalogo.tenant.application.TenantView;

import jakarta.validation.Valid;

/** Gestión de clientes (tenants). Solo un ADMIN de Norinti; la excepción es /current (cualquier usuario). */
@RestController
@RequestMapping("/api/v1/tenants")
public class TenantController {

    private final TenantService tenantService;

    public TenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    /** El cliente (empresa) del usuario autenticado: útil para mostrar el nombre en el encabezado del front. */
    @GetMapping("/current")
    public TenantView current(@AuthenticationPrincipal AuthenticatedUser user) {
        return tenantService.getById(user.tenantId());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<TenantView> list(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id"));
        return PageResponse.from(tenantService.findAll(pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public TenantView get(@PathVariable Long id) {
        return tenantService.getById(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public TenantView create(@Valid @RequestBody CreateTenantRequest request) {
        return tenantService.create(request.code(), request.name());
    }

    /** Renombrar o suspender/reactivar un cliente (no hay borrado físico). */
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public TenantView update(@PathVariable Long id, @Valid @RequestBody UpdateTenantRequest request) {
        return tenantService.update(id, request.name(), request.enabled());
    }
}
