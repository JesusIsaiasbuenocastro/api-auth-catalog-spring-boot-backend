package com.norinti.spring.app.catalogo.tenant.application;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.norinti.spring.app.catalogo.security.SessionRevoker;
import com.norinti.spring.app.catalogo.shared.exception.BusinessRuleException;
import com.norinti.spring.app.catalogo.shared.exception.ConflictException;
import com.norinti.spring.app.catalogo.shared.exception.ResourceNotFoundException;
import com.norinti.spring.app.catalogo.tenant.infrastructure.JpaTenantRepository;
import com.norinti.spring.app.catalogo.tenant.infrastructure.TenantEntity;

@Service
public class TenantServiceImpl implements TenantService {

    private static final Logger audit = LoggerFactory.getLogger("audit");

    private final JpaTenantRepository tenants;
    private final SessionRevoker sessionRevoker;

    public TenantServiceImpl(JpaTenantRepository tenants, SessionRevoker sessionRevoker) {
        this.tenants = tenants;
        this.sessionRevoker = sessionRevoker;
    }

    @Override
    @Transactional
    public TenantView create(String code, String name) {
        String normalized = code.trim().toLowerCase(Locale.ROOT);
        if (tenants.existsByCode(normalized)) {
            throw new ConflictException("Ya existe un cliente con ese código.", "TENANT_CODE_TAKEN");
        }
        return save(normalized, name.trim());
    }

    @Override
    @Transactional
    public TenantView createFromName(String name) {
        String base = slugify(name);
        if (base.isEmpty()) {
            base = "cliente";
        }
        // Sufijo aleatorio para evitar choques entre negocios con el mismo nombre
        for (int attempt = 0; attempt < 5; attempt++) {
            String code = base + "-" + UUID.randomUUID().toString().substring(0, 6);
            if (!tenants.existsByCode(code)) {
                return save(code, name.trim());
            }
        }
        throw new ConflictException("No se pudo generar un código único para el cliente.", "TENANT_CODE_TAKEN");
    }

    @Override
    @Transactional(readOnly = true)
    public TenantView getById(Long id) {
        return tenants.findById(id).map(TenantServiceImpl::toView)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente (tenant) no encontrado."));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TenantView> findByCode(String code) {
        return tenants.findByCode(code.trim().toLowerCase(Locale.ROOT)).map(TenantServiceImpl::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<TenantView> findAll(Pageable pageable) {
        return tenants.findAll(pageable).map(TenantServiceImpl::toView);
    }

    @Override
    @Transactional
    public TenantView update(Long id, String name, Boolean enabled) {
        TenantEntity entity = tenants.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente (tenant) no encontrado."));
        if (StringUtils.hasText(name)) {
            entity.setName(name.trim());
        }
        if (enabled != null) {
            entity.setEnabled(enabled);
        }
        TenantEntity saved = tenants.saveAndFlush(entity);
        if (Boolean.FALSE.equals(enabled)) {
            sessionRevoker.revokeAllForTenant(saved.getId()); // cliente suspendido: nadie de ese cliente puede renovar sesión
        }
        audit.info("audit event=tenant.updated id={} code={} enabled={}", saved.getId(), saved.getCode(), saved.isEnabled());
        return toView(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public TenantView requireActive(Long id) {
        TenantView tenant = getById(id);
        if (!tenant.enabled()) {
            throw new BusinessRuleException("El cliente está deshabilitado: no se le pueden asignar usuarios.", "TENANT_DISABLED");
        }
        return tenant;
    }

    private TenantView save(String code, String name) {
        TenantEntity entity = new TenantEntity();
        entity.setCode(code);
        entity.setName(name);
        entity.setEnabled(true);
        TenantEntity saved = tenants.saveAndFlush(entity);
        audit.info("audit event=tenant.created id={} code={}", saved.getId(), saved.getCode());
        return toView(saved);
    }

    private static TenantView toView(TenantEntity e) {
        return new TenantView(e.getId(), e.getCode(), e.getName(), e.isEnabled(), e.getCreatedAt());
    }

    /** "Panadería Lupita S.A." -> "panaderia-lupita-s-a" (sin acentos, solo a-z0-9 y guiones, máx. 40). */
    static String slugify(String input) {
        String noAccents = Normalizer.normalize(input == null ? "" : input, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String slug = noAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (slug.length() > 40) {
            slug = slug.substring(0, 40).replaceAll("-+$", "");
        }
        return slug;
    }
}
