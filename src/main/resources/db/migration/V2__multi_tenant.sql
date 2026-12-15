-- Multi-tenant: cada CLIENTE de Norinti es un tenant. Usuarios y catálogo pertenecen a un tenant.
-- Esta migración también convierte datos existentes si la V1 ya se había aplicado y hay filas.

CREATE TABLE tenants (
    id          BIGSERIAL PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL,            -- identificador corto y estable (slug): "panaderia-lupita"
    name        VARCHAR(150) NOT NULL,            -- nombre visible del cliente
    enabled     BOOLEAN      NOT NULL DEFAULT TRUE,   -- false = cliente suspendido (no puede iniciar sesión)
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_tenants_code UNIQUE (code)
);

-- Un tenant por cada valor distinto (sin distinguir mayúsculas) del antiguo texto users.tenant, si había usuarios.
-- GROUP BY lower(...) evita códigos duplicados cuando el mismo valor venía escrito con distinta capitalización.
INSERT INTO tenants (code, name)
SELECT lower(tenant), min(tenant) FROM users GROUP BY lower(tenant);

-- users: de texto libre a FK
ALTER TABLE users ADD COLUMN tenant_id BIGINT;
UPDATE users u SET tenant_id = t.id FROM tenants t WHERE t.code = lower(u.tenant);
ALTER TABLE users ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE users ADD CONSTRAINT fk_users_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id);
ALTER TABLE users DROP COLUMN tenant;
CREATE INDEX idx_users_tenant ON users (tenant_id);

-- catalog_items: el dueño pasa a ser el tenant; owner_id queda como created_by (auditoría)
ALTER TABLE catalog_items ADD COLUMN tenant_id BIGINT;
UPDATE catalog_items c SET tenant_id = u.tenant_id FROM users u WHERE u.id = c.owner_id;
ALTER TABLE catalog_items ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE catalog_items ADD CONSTRAINT fk_catalog_items_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id);
ALTER TABLE catalog_items RENAME COLUMN owner_id TO created_by;

-- El SKU ahora es único por tenant (cliente), no por usuario
ALTER TABLE catalog_items DROP CONSTRAINT uq_catalog_items_owner_sku;
ALTER TABLE catalog_items ADD CONSTRAINT uq_catalog_items_tenant_sku UNIQUE (tenant_id, sku);

DROP INDEX idx_catalog_items_owner_created;
CREATE INDEX idx_catalog_items_tenant_created ON catalog_items (tenant_id, created_at DESC);
