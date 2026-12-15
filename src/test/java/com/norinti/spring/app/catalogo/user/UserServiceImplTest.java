package com.norinti.spring.app.catalogo.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.norinti.spring.app.catalogo.security.Role;
import com.norinti.spring.app.catalogo.security.SessionRevoker;
import com.norinti.spring.app.catalogo.shared.exception.BusinessRuleException;
import com.norinti.spring.app.catalogo.shared.exception.ConflictException;
import com.norinti.spring.app.catalogo.tenant.application.TenantService;
import com.norinti.spring.app.catalogo.user.application.CreateUserCommand;
import com.norinti.spring.app.catalogo.user.application.UpdateUserCommand;
import com.norinti.spring.app.catalogo.user.application.UserServiceImpl;
import com.norinti.spring.app.catalogo.user.domain.User;
import com.norinti.spring.app.catalogo.user.domain.UserRepository;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    UserRepository repository;
    @Mock
    PasswordEncoder encoder;
    @Mock
    TenantService tenantService;
    @Mock
    SessionRevoker sessionRevoker;

    UserServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserServiceImpl(repository, encoder, tenantService, sessionRevoker);
    }

    private static User existing(Long id, Role role) {
        User u = new User();
        u.setId(id);
        u.setUsername("user" + id);
        u.setEmail("user" + id + "@x.com");
        u.setPassword("old-hash");
        u.setRole(role);
        u.setEnabled(true);
        u.setTenantId(1L);
        return u;
    }

    @Test
    void createNormalizesEncodesPasswordAndDefaultsToUserRole() {
        when(repository.existsByUsername("john")).thenReturn(false);
        when(repository.existsByEmail("john@x.com")).thenReturn(false);
        when(encoder.encode("secret123")).thenReturn("HASH");
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User created = service.create(new CreateUserCommand(" John ", "secret123", "John@X.com", null, 5L, null));

        assertThat(created.getUsername()).isEqualTo("john");
        assertThat(created.getEmail()).isEqualTo("john@x.com");
        assertThat(created.getPassword()).isEqualTo("HASH");
        assertThat(created.getRole()).isEqualTo(Role.USER);
        assertThat(created.isEnabled()).isTrue();
        assertThat(created.getTenantId()).isEqualTo(5L);
        verify(tenantService).requireActive(5L);
    }

    @Test
    void createRejectsDuplicateUsername() {
        when(repository.existsByUsername("john")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateUserCommand("john", "secret123", "j@x.com", null, 5L, null)))
                .isInstanceOf(ConflictException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void adminCannotDisableOwnAccount() {
        when(repository.findById(1L)).thenReturn(Optional.of(existing(1L, Role.ADMIN)));

        assertThatThrownBy(() -> service.disable(1L, 1L)).isInstanceOf(BusinessRuleException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void adminCannotDemoteSelf() {
        when(repository.findById(1L)).thenReturn(Optional.of(existing(1L, Role.ADMIN)));

        var cmd = new UpdateUserCommand(null, null, null, Role.USER, null, null);
        assertThatThrownBy(() -> service.update(1L, cmd, 1L)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void adminCanChangeRoleAndResetPasswordOfAnotherUser() {
        when(repository.findById(2L)).thenReturn(Optional.of(existing(2L, Role.USER)));
        when(encoder.encode("newpass123")).thenReturn("NEW-HASH");
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User updated = service.update(2L, new UpdateUserCommand(null, "Nuevo Nombre", null, Role.ADMIN, false, "newpass123"), 1L);

        assertThat(updated.getRole()).isEqualTo(Role.ADMIN);
        assertThat(updated.isEnabled()).isFalse();
        assertThat(updated.getFullName()).isEqualTo("Nuevo Nombre");
        assertThat(updated.getPassword()).isEqualTo("NEW-HASH");
        verify(sessionRevoker).revokeAllForUser(2L); // rol, estado y contraseña cambiaron: sus sesiones se cierran
    }

    @Test
    void updateRejectsEmailUsedByAnotherUser() {
        when(repository.findById(2L)).thenReturn(Optional.of(existing(2L, Role.USER)));
        when(repository.findByEmail("taken@x.com")).thenReturn(Optional.of(existing(3L, Role.USER)));

        var cmd = new UpdateUserCommand("taken@x.com", null, null, null, null, null);
        assertThatThrownBy(() -> service.update(2L, cmd, 1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void createRejectsUsersForSuspendedTenant() {
        when(tenantService.requireActive(9L))
                .thenThrow(new BusinessRuleException("El cliente está deshabilitado.", "TENANT_DISABLED"));

        var cmd = new CreateUserCommand("john", "secret123", "j@x.com", null, 9L, null);
        assertThatThrownBy(() -> service.create(cmd)).isInstanceOf(BusinessRuleException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void adminCanMoveUserToAnotherActiveTenant() {
        when(repository.findById(2L)).thenReturn(Optional.of(existing(2L, Role.USER)));
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User moved = service.update(2L, new UpdateUserCommand(null, null, 8L, null, null, null), 1L);

        assertThat(moved.getTenantId()).isEqualTo(8L);
        verify(tenantService).requireActive(8L);
    }

    @Test
    void disablingAUserClosesTheirSessions() {
        when(repository.findById(2L)).thenReturn(Optional.of(existing(2L, Role.USER)));
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        service.disable(2L, 1L);

        verify(sessionRevoker).revokeAllForUser(2L);
    }

    @Test
    void harmlessUpdateDoesNotCloseSessions() {
        when(repository.findById(2L)).thenReturn(Optional.of(existing(2L, Role.USER)));
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        service.update(2L, new UpdateUserCommand(null, "Solo cambio de nombre", null, null, null, null), 1L);

        verify(sessionRevoker, never()).revokeAllForUser(any());
    }
}
