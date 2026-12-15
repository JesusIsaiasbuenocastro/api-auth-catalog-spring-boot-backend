package com.norinti.spring.app.catalogo.user.domain;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.norinti.spring.app.catalogo.security.Role;

/** Puerto de salida: el servicio depende de esta interfaz, no de JPA ni de PostgreSQL. */
public interface UserRepository {
    User save(User user);

    Optional<User> findById(Long id);

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByRole(Role role);

    Page<User> findAll(Pageable pageable);

    Page<User> findByTenantId(Long tenantId, Pageable pageable);
}
