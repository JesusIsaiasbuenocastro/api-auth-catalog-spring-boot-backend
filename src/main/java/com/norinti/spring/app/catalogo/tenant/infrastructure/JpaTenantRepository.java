package com.norinti.spring.app.catalogo.tenant.infrastructure;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaTenantRepository extends JpaRepository<TenantEntity, Long> {

    Optional<TenantEntity> findByCode(String code);

    boolean existsByCode(String code);
}
