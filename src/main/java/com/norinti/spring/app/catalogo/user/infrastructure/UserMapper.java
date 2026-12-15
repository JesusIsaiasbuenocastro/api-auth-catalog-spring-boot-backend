package com.norinti.spring.app.catalogo.user.infrastructure;

import com.norinti.spring.app.catalogo.user.domain.User;

/** Traduce entre el modelo de dominio y la entidad JPA (conserva id y fechas). */
final class UserMapper {

    private UserMapper() {
    }

    static User toDomain(UserEntity e) {
        User u = new User();
        u.setId(e.getId());
        u.setUsername(e.getUsername());
        u.setPassword(e.getPassword());
        u.setEmail(e.getEmail());
        u.setFullName(e.getFullName());
        u.setTenantId(e.getTenantId());
        u.setRole(e.getRole());
        u.setEnabled(e.isEnabled());
        u.setCreatedAt(e.getCreatedAt());
        u.setUpdatedAt(e.getUpdatedAt());
        return u;
    }

    static UserEntity toEntity(User u) {
        UserEntity e = new UserEntity();
        e.setId(u.getId());
        e.setUsername(u.getUsername());
        e.setPassword(u.getPassword());
        e.setEmail(u.getEmail());
        e.setFullName(u.getFullName());
        e.setTenantId(u.getTenantId());
        e.setRole(u.getRole());
        e.setEnabled(u.isEnabled());
        e.setCreatedAt(u.getCreatedAt());
        e.setUpdatedAt(u.getUpdatedAt());
        return e;
    }
}
