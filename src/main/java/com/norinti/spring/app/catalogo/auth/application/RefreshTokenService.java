package com.norinti.spring.app.catalogo.auth.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.norinti.spring.app.catalogo.auth.infrastructure.JpaRefreshTokenRepository;
import com.norinti.spring.app.catalogo.auth.infrastructure.RefreshTokenEntity;
import com.norinti.spring.app.catalogo.security.SessionRevoker;
import com.norinti.spring.app.catalogo.shared.exception.ApiException;

/**
 * Refresh tokens con ROTACIÓN y DETECCIÓN DE REUTILIZACIÓN:
 *  - Opacos y aleatorios (256 bits). En BD solo se guarda su hash SHA-256.
 *  - Cada refresh consume el token y entrega uno nuevo de la misma familia (sesión).
 *  - Si llega un token YA consumido, hay dos opciones: fue una carrera legítima (dos pestañas, dentro del periodo
 *    de gracia) o el token fue robado y alguien lo reusa. Fuera del periodo de gracia se revoca TODA la familia.
 */
@Service
public class RefreshTokenService implements SessionRevoker {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final Logger audit = LoggerFactory.getLogger("audit");

    /** Token recién emitido (el valor en claro solo existe aquí y en la respuesta al cliente). */
    public record Issued(String token, Instant expiresAt, long expiresInSeconds) {
    }

    /** Resultado de una rotación exitosa. */
    public record Rotated(Long userId, Long tenantId, UUID familyId, Issued next) {
    }

    private final JpaRefreshTokenRepository repo;
    private final RefreshProperties props;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(JpaRefreshTokenRepository repo, RefreshProperties props, Clock clock) {
        this.repo = repo;
        this.props = props;
        this.clock = clock;
    }

    /** Nueva sesión (login): abre una familia nueva. */
    @Transactional
    public Issued issueNewFamily(Long userId, Long tenantId) {
        Instant now = clock.instant();
        return create(userId, tenantId, UUID.randomUUID(), now, now);
    }

    /**
     * Consume el token presentado y entrega uno nuevo.
     * noRollbackFor: cuando se detecta reutilización se revoca la familia Y se lanza una excepción; sin esto la
     * excepción desharía la propia revocación y el robo quedaría sin castigo.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Rotated rotate(String presented) {
        Instant now = clock.instant();
        RefreshTokenEntity current = repo.findByTokenHash(hash(presented))
                .orElseThrow(() -> unauthorized("INVALID_REFRESH_TOKEN", "El refresh token no es válido."));

        Long id = current.getId();
        Long userId = current.getUserId();
        Long tenantId = current.getTenantId();
        UUID family = current.getFamilyId();
        Instant familyStart = current.getFamilyStartedAt();
        Instant revokedAt = current.getRevokedAt();
        Instant expiresAt = current.getExpiresAt();

        if (revokedAt != null) {
            return handleAlreadyUsed(userId, tenantId, family, revokedAt, now);
        }
        if (!expiresAt.isAfter(now) || !familyStart.plus(props.maxLifetimeDays(), ChronoUnit.DAYS).isAfter(now)) {
            throw unauthorized("REFRESH_TOKEN_EXPIRED", "Tu sesión expiró. Inicia sesión de nuevo.");
        }

        // Consumo atómico: si otra petición lo consumió justo antes, aquí obtenemos 0 filas.
        if (repo.markRevoked(id, now) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "REFRESH_IN_PROGRESS",
                    "Este refresh token acaba de usarse. Usa el token más reciente que recibiste.");
        }
        Issued next = create(userId, tenantId, family, familyStart, now);
        return new Rotated(userId, tenantId, family, next);
    }

    private Rotated handleAlreadyUsed(Long userId, Long tenantId, UUID family, Instant revokedAt, Instant now) {
        if (revokedAt.plusSeconds(props.reuseGraceSeconds()).isAfter(now)) {
            // Carrera legítima: dos pestañas refrescaron a la vez. No se castiga; el cliente debe usar el token nuevo.
            throw new ApiException(HttpStatus.CONFLICT, "REFRESH_IN_PROGRESS",
                    "Este refresh token acaba de usarse. Usa el token más reciente que recibiste.");
        }
        repo.revokeFamily(family, now);
        log.warn("Reutilización de refresh token detectada: se revocó la sesión completa user={} tenant={}", userId, tenantId);
        audit.warn("audit event=refresh.reuse_detected user={} tenant={}", userId, tenantId);
        throw unauthorized("REFRESH_TOKEN_REUSED", "Tu sesión fue cerrada por seguridad. Inicia sesión de nuevo.");
    }

    /** Logout: cierra la sesión (familia) a la que pertenece el token. Idempotente: si no existe, no hace nada. */
    @Transactional
    public void revokeFamilyOf(String presented) {
        repo.findByTokenHash(hash(presented)).ifPresent(t -> repo.revokeFamily(t.getFamilyId(), clock.instant()));
    }

    @Transactional
    public void revokeFamily(UUID familyId) {
        repo.revokeFamily(familyId, clock.instant());
    }

    @Override
    @Transactional
    public void revokeAllForUser(Long userId) {
        int n = repo.revokeAllForUser(userId, clock.instant());
        if (n > 0) {
            audit.info("audit event=sessions.revoked scope=user id={} tokens={}", userId, n);
        }
    }

    @Override
    @Transactional
    public void revokeAllForTenant(Long tenantId) {
        int n = repo.revokeAllForTenant(tenantId, clock.instant());
        if (n > 0) {
            audit.info("audit event=sessions.revoked scope=tenant id={} tokens={}", tenantId, n);
        }
    }

    /** Limpieza: borra tokens vencidos hace más de 7 días (se conservan unos días para poder detectar reutilización). */
    @Transactional
    public int purgeExpired() {
        return repo.deleteExpiredBefore(clock.instant().minus(Duration.ofDays(7)));
    }

    private Issued create(Long userId, Long tenantId, UUID family, Instant familyStart, Instant now) {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        Instant expiresAt = now.plus(props.expirationDays(), ChronoUnit.DAYS);
        Instant hardCap = familyStart.plus(props.maxLifetimeDays(), ChronoUnit.DAYS);
        if (expiresAt.isAfter(hardCap)) {
            expiresAt = hardCap; // nunca pasa del tope absoluto de la sesión
        }
        repo.save(new RefreshTokenEntity(userId, tenantId, hash(token), family, familyStart, expiresAt, now));
        return new Issued(token, expiresAt, Duration.between(now, expiresAt).getSeconds());
    }

    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private static ApiException unauthorized(String code, String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, code, message);
    }
}
