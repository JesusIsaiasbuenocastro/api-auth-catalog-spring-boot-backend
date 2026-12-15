package com.norinti.spring.app.catalogo.user.api.dto;

import java.time.Instant;

import com.norinti.spring.app.catalogo.security.Role;
import com.norinti.spring.app.catalogo.user.domain.User;

/** Nunca incluye el password (ni su hash). */
public record UserResponse(Long id, String username, String email, String fullName, Long tenantId,
                           Role role, boolean enabled, Instant createdAt) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getEmail(), u.getFullName(), u.getTenantId(),
                u.getRole(), u.isEnabled(), u.getCreatedAt());
    }
}
