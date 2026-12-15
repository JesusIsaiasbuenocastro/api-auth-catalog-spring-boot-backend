-- Esquema inicial. Flyway lo ejecuta una sola vez; para cambios futuros crea V2__..., V3__... (nunca edites una migración ya aplicada).

CREATE TABLE users (
    id          BIGSERIAL PRIMARY KEY,
    username    VARCHAR(50)  NOT NULL,
    password    VARCHAR(100) NOT NULL,           -- hash BCrypt
    email       VARCHAR(254) NOT NULL,
    full_name   VARCHAR(120),
    tenant      VARCHAR(64)  NOT NULL,
    role        VARCHAR(20)  NOT NULL,
    enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT uq_users_email    UNIQUE (email),
    CONSTRAINT ck_users_role     CHECK (role IN ('ADMIN', 'USER'))
);

CREATE TABLE catalog_items (
    id          BIGSERIAL PRIMARY KEY,
    owner_id    BIGINT         NOT NULL REFERENCES users (id),
    name        VARCHAR(150)   NOT NULL,
    description VARCHAR(2000),
    sku         VARCHAR(64),
    price       NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    currency    VARCHAR(3)     NOT NULL DEFAULT 'MXN',
    active      BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_catalog_items_owner_sku UNIQUE (owner_id, sku)   -- varios NULL permitidos en PostgreSQL
);

CREATE INDEX idx_catalog_items_owner_created ON catalog_items (owner_id, created_at DESC);

CREATE TABLE catalog_item_images (
    id           BIGSERIAL PRIMARY KEY,
    item_id      BIGINT       NOT NULL REFERENCES catalog_items (id) ON DELETE CASCADE,
    object_key   VARCHAR(255) NOT NULL,
    content_type VARCHAR(50)  NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    position     INTEGER      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_catalog_item_images_key UNIQUE (object_key)
);

CREATE INDEX idx_catalog_item_images_item ON catalog_item_images (item_id, position);
