package com.norinti.spring.app.catalogo.user.application;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.norinti.spring.app.catalogo.user.domain.User;

public interface UserService {

    User create(CreateUserCommand command);

    User getById(Long id);

    Optional<User> findByUsername(String username);

    /** @param tenantId si no es null, solo los usuarios de ese cliente; si es null, todos (uso exclusivo de ADMIN) */
    Page<User> findAll(String tenantId, Pageable pageable);

    /** @param actingUserId admin que ejecuta el cambio (para impedir que se auto-bloquee) */
    User update(Long id, UpdateUserCommand command, Long actingUserId);

    /** Baja lógica (enabled=false). No borra filas para no dejar catálogos/imágenes huérfanos. */
    void disable(Long id, Long actingUserId);

    boolean existsAdmin();
}
