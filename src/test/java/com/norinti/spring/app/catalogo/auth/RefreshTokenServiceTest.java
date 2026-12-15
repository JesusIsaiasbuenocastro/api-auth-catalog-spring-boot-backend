package com.norinti.spring.app.catalogo.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.norinti.spring.app.catalogo.auth.application.RefreshProperties;
import com.norinti.spring.app.catalogo.auth.application.RefreshTokenService;
import com.norinti.spring.app.catalogo.auth.application.RefreshTokenService.Issued;
import com.norinti.spring.app.catalogo.auth.application.RefreshTokenService.Rotated;
import com.norinti.spring.app.catalogo.auth.infrastructure.JpaRefreshTokenRepository;
import com.norinti.spring.app.catalogo.auth.infrastructure.RefreshTokenEntity;
import com.norinti.spring.app.catalogo.shared.exception.ApiException;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");

    @Mock
    JpaRefreshTokenRepository repo;

    RefreshTokenService service;

    @BeforeEach
    void setUp() {
        // 14 días por token, 30 días tope absoluto, 10 s de gracia
        service = new RefreshTokenService(repo, new RefreshProperties(14, 30, 10), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /** Entidad simulada: la entidad real no tiene setters (es inmutable), así que se simula su estado. */
    private static RefreshTokenEntity stored(Instant revokedAt, Instant expiresAt, Instant familyStart, UUID family) {
        RefreshTokenEntity e = mock(RefreshTokenEntity.class);
        lenient().when(e.getId()).thenReturn(10L);
        lenient().when(e.getUserId()).thenReturn(1L);
        lenient().when(e.getTenantId()).thenReturn(5L);
        lenient().when(e.getFamilyId()).thenReturn(family);
        lenient().when(e.getFamilyStartedAt()).thenReturn(familyStart);
        lenient().when(e.getExpiresAt()).thenReturn(expiresAt);
        lenient().when(e.getRevokedAt()).thenReturn(revokedAt);
        return e;
    }

    private static void assertCode(Throwable t, String status, String code) {
        assertThat(t).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getCode()).isEqualTo(code);
            assertThat(String.valueOf(e.getStatus().value())).isEqualTo(status);
        });
    }

    @Test
    void loginStoresOnlyTheHashNeverTheToken() {
        Issued issued = service.issueNewFamily(1L, 5L);

        ArgumentCaptor<RefreshTokenEntity> captor = ArgumentCaptor.forClass(RefreshTokenEntity.class);
        verify(repo).save(captor.capture());
        RefreshTokenEntity saved = captor.getValue();

        assertThat(issued.token()).hasSizeGreaterThan(40);                     // 256 bits en base64url
        assertThat(saved.getTokenHash()).isEqualTo(RefreshTokenService.hash(issued.token()));
        assertThat(saved.getTokenHash()).isNotEqualTo(issued.token());
        assertThat(saved.getTokenHash()).hasSize(64);                           // SHA-256 en hex
        assertThat(saved.getExpiresAt()).isEqualTo(NOW.plus(14, ChronoUnit.DAYS));
    }

    @Test
    void rotateConsumesTheOldTokenAndIssuesANewOneInTheSameFamily() {
        UUID family = UUID.randomUUID();
        when(repo.findByTokenHash(RefreshTokenService.hash("old")))
                .thenReturn(Optional.of(stored(null, NOW.plus(5, ChronoUnit.DAYS), NOW.minus(2, ChronoUnit.DAYS), family)));
        when(repo.markRevoked(10L, NOW)).thenReturn(1);

        Rotated r = service.rotate("old");

        assertThat(r.userId()).isEqualTo(1L);
        assertThat(r.tenantId()).isEqualTo(5L);
        assertThat(r.familyId()).isEqualTo(family);
        assertThat(r.next().token()).isNotEqualTo("old");
        ArgumentCaptor<RefreshTokenEntity> captor = ArgumentCaptor.forClass(RefreshTokenEntity.class);
        verify(repo).save(captor.capture());
        assertThat(captor.getValue().getFamilyId()).isEqualTo(family);
    }

    @Test
    void unknownTokenIsRejected() {
        when(repo.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("nope")).satisfies(t -> assertCode(t, "401", "INVALID_REFRESH_TOKEN"));
    }

    @Test
    void expiredTokenIsRejected() {
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(
                stored(null, NOW.minusSeconds(1), NOW.minus(20, ChronoUnit.DAYS), UUID.randomUUID())));

        assertThatThrownBy(() -> service.rotate("x")).satisfies(t -> assertCode(t, "401", "REFRESH_TOKEN_EXPIRED"));
    }

    @Test
    void reusingAnAlreadyUsedTokenOutsideTheGraceWindowRevokesTheWholeSession() {
        UUID family = UUID.randomUUID();
        // consumido hace 5 minutos (fuera de los 10 s de gracia): alguien lo está reusando = posible robo
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(
                stored(NOW.minus(5, ChronoUnit.MINUTES), NOW.plus(5, ChronoUnit.DAYS), NOW.minus(1, ChronoUnit.DAYS), family)));

        assertThatThrownBy(() -> service.rotate("stolen")).satisfies(t -> assertCode(t, "401", "REFRESH_TOKEN_REUSED"));

        verify(repo).revokeFamily(eq(family), eq(NOW));
        verify(repo, never()).save(any());
    }

    @Test
    void reuseInsideTheGraceWindowIsARaceNotAnAttack() {
        UUID family = UUID.randomUUID();
        // consumido hace 3 s: dos pestañas refrescaron casi a la vez
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(
                stored(NOW.minusSeconds(3), NOW.plus(5, ChronoUnit.DAYS), NOW.minus(1, ChronoUnit.DAYS), family)));

        assertThatThrownBy(() -> service.rotate("tab2")).satisfies(t -> assertCode(t, "409", "REFRESH_IN_PROGRESS"));

        verify(repo, never()).revokeFamily(any(), any()); // NO se castiga la sesión legítima
    }

    @Test
    void losingTheAtomicRaceDoesNotIssueASecondToken() {
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(
                stored(null, NOW.plus(5, ChronoUnit.DAYS), NOW.minus(1, ChronoUnit.DAYS), UUID.randomUUID())));
        when(repo.markRevoked(10L, NOW)).thenReturn(0); // otra petición lo consumió justo antes

        assertThatThrownBy(() -> service.rotate("x")).satisfies(t -> assertCode(t, "409", "REFRESH_IN_PROGRESS"));

        verify(repo, never()).save(any());
    }

    @Test
    void newTokenNeverOutlivesTheAbsoluteSessionCap() {
        Instant familyStart = NOW.minus(29, ChronoUnit.DAYS); // tope absoluto: familyStart + 30 días = en 1 día
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(
                stored(null, NOW.plus(2, ChronoUnit.DAYS), familyStart, UUID.randomUUID())));
        when(repo.markRevoked(10L, NOW)).thenReturn(1);

        Rotated r = service.rotate("x");

        assertThat(r.next().expiresAt()).isEqualTo(familyStart.plus(30, ChronoUnit.DAYS)); // no now+14d
    }

    @Test
    void sessionPastTheAbsoluteCapCannotRefreshEvenWithAFreshToken() {
        Instant familyStart = NOW.minus(31, ChronoUnit.DAYS);
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(
                stored(null, NOW.plus(5, ChronoUnit.DAYS), familyStart, UUID.randomUUID())));

        assertThatThrownBy(() -> service.rotate("x")).satisfies(t -> assertCode(t, "401", "REFRESH_TOKEN_EXPIRED"));
    }

    @Test
    void revokeAllForUserAndTenantDelegateToTheRepository() {
        service.revokeAllForUser(7L);
        service.revokeAllForTenant(5L);

        verify(repo).revokeAllForUser(7L, NOW);
        verify(repo).revokeAllForTenant(5L, NOW);
    }
}
