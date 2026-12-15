package com.norinti.spring.app.catalogo.tenant.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;


class TenantSlugTest {

    @Test
    void removesAccentsAndPunctuation() {
        assertThat(TenantServiceImpl.slugify("Panadería Lupita S.A.")).isEqualTo("panaderia-lupita-s-a");
    }

    @Test
    void collapsesSymbolsAndTrimsDashes() {
        assertThat(TenantServiceImpl.slugify("  --Café & Té!!  ")).isEqualTo("cafe-te");
    }

    @Test
    void limitsLengthWithoutTrailingDash() {
        String slug = TenantServiceImpl.slugify("a".repeat(39) + " bbbbbbbbbb");
        assertThat(slug.length()).isLessThanOrEqualTo(40);
        assertThat(slug).doesNotEndWith("-");
    }

    @Test
    void emptyWhenNothingUsable() {
        assertThat(TenantServiceImpl.slugify("¡¡¡")).isEmpty();
        assertThat(TenantServiceImpl.slugify(null)).isEmpty();
    }
}
