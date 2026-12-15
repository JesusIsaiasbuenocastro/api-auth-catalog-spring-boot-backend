package com.norinti.spring.app.catalogo.user.infrastructure;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.norinti.spring.app.catalogo.security.Role;
import com.norinti.spring.app.catalogo.user.domain.User;
import com.norinti.spring.app.catalogo.user.domain.UserRepository;

/** Adaptador: implementa el puerto UserRepository usando Spring Data JPA sobre PostgreSQL. */
@Repository
public class JpaPostgresqlRepository implements UserRepository {

    private final JpaUserRepository jpa;

    public JpaPostgresqlRepository(JpaUserRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public User save(User user) {
        return UserMapper.toDomain(jpa.save(UserMapper.toEntity(user)));
    }

    @Override
    public Optional<User> findById(Long id) {
        return jpa.findById(id).map(UserMapper::toDomain);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return jpa.findByUsername(username).map(UserMapper::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return jpa.findByEmail(email).map(UserMapper::toDomain);
    }

    @Override
    public boolean existsByUsername(String username) {
        return jpa.existsByUsername(username);
    }

    @Override
    public boolean existsByEmail(String email) {
        return jpa.existsByEmail(email);
    }

    @Override
    public boolean existsByRole(Role role) {
        return jpa.existsByRole(role);
    }

    @Override
    public Page<User> findAll(Pageable pageable) {
        return jpa.findAll(pageable).map(UserMapper::toDomain);
    }

    @Override
    public Page<User> findByTenantId(Long tenantId, Pageable pageable) {
        return jpa.findByTenantId(tenantId, pageable).map(UserMapper::toDomain);
    }
}
