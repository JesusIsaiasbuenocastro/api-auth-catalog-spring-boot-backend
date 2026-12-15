package com.norinti.spring.app.catalogo.siteconfig.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.norinti.spring.app.catalogo.shared.exception.ConflictException;

/**
 * Acceso a tenant_site_config con JDBC directo (no JPA): el JSON se guarda como JSONB con un cast explícito
 * (?::jsonb), sin depender de cómo Hibernate mapee tipos JSON. Una fila por cliente.
 */
@Repository
public class SiteConfigRepository {

    public record Row(String json, long version) {
    }

    private final JdbcTemplate jdbc;

    public SiteConfigRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Row> find(Long tenantId) {
        List<Row> rows = jdbc.query(
                "SELECT config::text, version FROM tenant_site_config WHERE tenant_id = ?",
                (rs, i) -> new Row(rs.getString(1), rs.getLong(2)),
                tenantId);
        return rows.stream().findFirst();
    }

    /**
     * Inserta o reemplaza la configuración del cliente en UNA sola sentencia atómica.
     * Si se pasa expectedVersion, solo actualiza si la versión guardada coincide (evita pisar cambios de otra
     * pestaña o usuario del mismo cliente); si no coincide lanza 409.
     *
     * @return la nueva versión
     */
    public long upsert(Long tenantId, String json, Long userId, Long expectedVersion) {
        String sql = "INSERT INTO tenant_site_config (tenant_id, config, updated_by) VALUES (?, ?::jsonb, ?) "
                + "ON CONFLICT (tenant_id) DO UPDATE SET config = EXCLUDED.config, "
                + "version = tenant_site_config.version + 1, updated_by = EXCLUDED.updated_by, updated_at = now()"
                + (expectedVersion != null ? " WHERE tenant_site_config.version = ?" : "")
                + " RETURNING version";
        Object[] args = expectedVersion != null
                ? new Object[] {tenantId, json, userId, expectedVersion}
                : new Object[] {tenantId, json, userId};
        List<Long> result = jdbc.query(sql, (rs, i) -> rs.getLong(1), args);
        if (result.isEmpty()) {
            throw new ConflictException(
                    "La configuración cambió desde que la cargaste. Recárgala para no perder cambios de otra persona.",
                    "CONFIG_VERSION_CONFLICT");
        }
        return result.get(0);
    }
}
