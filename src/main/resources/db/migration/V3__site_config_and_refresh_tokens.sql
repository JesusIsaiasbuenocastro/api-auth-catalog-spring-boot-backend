-- V3: configuración JSON por cliente (reemplaza al catálogo relacional) y refresh tokens.

-- Una fila por cliente (tenant) con TODA su configuración como JSONB: { cfg, why, cats, items }.
CREATE TABLE tenant_site_config (
    tenant_id      BIGINT      PRIMARY KEY REFERENCES tenants (id) ON DELETE CASCADE,
    config         JSONB       NOT NULL,
    schema_version INTEGER     NOT NULL DEFAULT 1,          -- versión del FORMATO del JSON (para migrarlo en el futuro)
    version        BIGINT      NOT NULL DEFAULT 1,          -- se incrementa en cada guardado (control de concurrencia / ETag)
    updated_by     BIGINT      REFERENCES users (id),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_site_config_is_object CHECK (jsonb_typeof(config) = 'object')
);

-- Refresh tokens: solo se guarda el HASH (SHA-256 hex), nunca el token.
CREATE TABLE refresh_tokens (
    id                BIGSERIAL   PRIMARY KEY,
    user_id           BIGINT      NOT NULL REFERENCES users (id),
    tenant_id         BIGINT      NOT NULL REFERENCES tenants (id),
    token_hash        VARCHAR(64) NOT NULL,
    family_id         UUID        NOT NULL,                  -- todos los tokens de una misma sesión comparten familia
    family_started_at TIMESTAMPTZ NOT NULL,                  -- inicio de la sesión (para el tope absoluto)
    expires_at        TIMESTAMPTZ NOT NULL,
    revoked_at        TIMESTAMPTZ,                           -- NULL = vigente; con valor = ya usado o revocado
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_tokens_family  ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_user    ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_tenant  ON refresh_tokens (tenant_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);

-- NOTA: las tablas catalog_items y catalog_item_images (V1/V2) ya no las usa la aplicación.
-- NO se borran aquí para no destruir datos sin que lo decidas. Cuando confirmes que no las necesitas,
-- ejecuta manualmente: src/main/resources/db/optional/drop_legacy_catalog.sql
