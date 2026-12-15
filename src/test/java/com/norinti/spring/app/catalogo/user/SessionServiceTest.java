package com.norinti.spring.app.catalogo.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.norinti.spring.app.catalogo.security.AuthenticatedUser;
import com.norinti.spring.app.catalogo.security.Role;
import com.norinti.spring.app.catalogo.shared.exception.ApiException;
import com.norinti.spring.app.catalogo.tenant.application.TenantService;
import com.norinti.spring.app.catalogo.tenant.application.TenantView;
import com.norinti.spring.app.catalogo.user.application.SessionInfo;
import com.norinti.spring.app.catalogo.user.application.SessionService;
import com.norinti.spring.app.catalogo.user.domain.User;
import com.norinti.spring.app.catalogo.user.domain.UserRepository;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock
    UserRepository users;
    @Mock
    TenantService tenants;

    SessionService service;
    final AuthenticatedUser principal = new AuthenticatedUser(1L, 5L, "ana", Role.USER);

    @BeforeEach
    void setUp() {
        service = new SessionService(users, tenants);
    }

    private static User user(boolean enabled, Long tenantId) {
        User u = new User();
        u.setId(1L);
        u.setUsername("ana");
        u.setEnabled(enabled);
        u.setTenantId(tenantId);
        u.setRole(Role.USER);
        return u;
    }

    private static TenantView tenant(boolean enabled) {
        return new TenantView(5L, "acme", "Acme", enabled, Instant.parse("2026-01-01T00:00:00Z"));
    }

    private static void assertCode(Throwable t, String code) {
        assertThat(t).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo(code));
    }

    @Test
    void validSessionReturnsCurrentUserAndTenant() {
        when(users.findById(1L)).thenReturn(Optional.of(user(true, 5L)));
        when(tenants.getById(5L)).thenReturn(tenant(true));

        SessionInfo info = service.validate(principal);

        assertThat(info.user().getUsername()).isEqualTo("ana");
        assertThat(info.tenant().code()).isEqualTo("acme");
    }

    @Test
    void unknownUserIsInvalid() {
        when(users.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.validate(principal)).satisfies(t -> assertCode(t, "SESSION_INVALID"));
    }

    @Test
    void disabledUserIsInvalidEvenWithAValidToken() {
        when(users.findById(1L)).thenReturn(Optional.of(user(false, 5L)));

        assertThatThrownBy(() -> service.validate(principal)).satisfies(t -> assertCode(t, "SESSION_INVALID"));
    }

    @Test
    void userMovedToAnotherTenantIsStale() {
        when(users.findById(1L)).thenReturn(Optional.of(user(true, 9L))); // el token dice tenant 5

        assertThatThrownBy(() -> service.validate(principal)).satisfies(t -> assertCode(t, "SESSION_STALE"));
    }

    @Test
    void suspendedTenantIsRejected() {
        when(users.findById(1L)).thenReturn(Optional.of(user(true, 5L)));
        when(tenants.getById(5L)).thenReturn(tenant(false));

        assertThatThrownBy(() -> service.validate(principal)).satisfies(t -> assertCode(t, "TENANT_DISABLED"));
    }
}
