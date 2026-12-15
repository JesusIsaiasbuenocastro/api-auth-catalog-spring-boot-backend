package com.norinti.spring.app.catalogo.tenant.application;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TenantService {

    /** Alta de un cliente con código explícito (lo usa el ADMIN). */
    TenantView create(String code, String name);

    /** Alta de un cliente con código autogenerado a partir del nombre (auto-registro). */
    TenantView createFromName(String name);

    TenantView getById(Long id);

    Optional<TenantView> findByCode(String code);

    Page<TenantView> findAll(Pageable pageable);

    /** Actualización parcial: null = no cambia. enabled=false suspende al cliente. */
    TenantView update(Long id, String name, Boolean enabled);

    /**
     * Garantiza que el tenant existe y está habilitado (para asignarle usuarios).
     * @throws com.norinti.spring.app.catalogo.shared.exception.ResourceNotFoundException si no existe
     * @throws com.norinti.spring.app.catalogo.shared.exception.BusinessRuleException si está suspendido
     */
    TenantView requireActive(Long id);
}
