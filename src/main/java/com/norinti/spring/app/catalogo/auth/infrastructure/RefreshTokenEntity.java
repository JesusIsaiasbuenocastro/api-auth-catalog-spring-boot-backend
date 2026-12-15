package com.norinti.spring.app.catalogo.auth.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un refresh token emitido. NUNCA se guarda el token, solo su hash SHA-256: si la base de datos se filtra,
 * los hashes no sirven para iniciar sesión. Los tokens de una misma sesión comparten familyId (cada refresh
 * genera uno nuevo y revoca el anterior; si alguien reusa uno ya revocado, se revoca toda la familia).
 */
@Entity
@Table(name = "refresh_tokens")
public class RefreshTokenEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Copia del tenant del usuario al emitir: permite revocar por cliente sin unir tablas. */
    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    @Column(name = "family_started_at", nullable = false)
    private Instant familyStartedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RefreshTokenEntity() {
    }

    public RefreshTokenEntity(Long userId, Long tenantId, String tokenHash, UUID familyId,
                              Instant familyStartedAt, Instant expiresAt, Instant createdAt) {
        this.userId = userId;
        this.tenantId = tenantId;
        this.tokenHash = tokenHash;
        this.familyId = familyId;
        this.familyStartedAt = familyStartedAt;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getTenantId() { return tenantId; }
    public String getTokenHash() { return tokenHash; }
    public UUID getFamilyId() { return familyId; }
    public Instant getFamilyStartedAt() { return familyStartedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
