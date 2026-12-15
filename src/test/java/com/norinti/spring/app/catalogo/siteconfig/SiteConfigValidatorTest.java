package com.norinti.spring.app.catalogo.siteconfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.norinti.spring.app.catalogo.shared.exception.ApiException;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Category;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Cfg;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Item;
import com.norinti.spring.app.catalogo.siteconfig.application.SiteConfigValidator;

class SiteConfigValidatorTest {

    final SiteConfigValidator validator = new SiteConfigValidator();

    static Cfg cfg(String name) {
        return new Cfg(name, null, null, null, null, null, null, null, null, null);
    }

    static Item item(String id, String cat, String price, Boolean active) {
        return new Item(id, cat, "Producto " + id, null, new BigDecimal(price), active, null);
    }

    @Test
    void fillsNullsTrimsAndNormalizesPriceAndActive() {
        var in = new SiteConfigDto(cfg("  Decolors  "), null,
                List.of(new Category("cumple", "Cumpleaños", null)),
                List.of(item("c1", "cumple", "1900", null)));

        SiteConfigDto out = validator.normalize(in);

        assertThat(out.cfg().name()).isEqualTo("Decolors");
        assertThat(out.cfg().tag()).isEmpty();            // null -> ""
        assertThat(out.why()).isEmpty();                  // null -> lista vacía
        assertThat(out.items().get(0).price()).isEqualByComparingTo("1900.00");
        assertThat(out.items().get(0).price().scale()).isEqualTo(2);
        assertThat(out.items().get(0).active()).isTrue(); // null -> true
        assertThat(out.items().get(0).imgs()).isEmpty();
    }

    @Test
    void stripsControlCharactersThatWouldBreakJsonb() {
        var in = new SiteConfigDto(cfg("Deco\u0000Colors\u0007"), List.of(), List.of(), List.of());

        assertThat(validator.normalize(in).cfg().name()).isEqualTo("DecoColors");
    }

    @Test
    void keepsLineBreaksInLongTexts() {
        var c = new Cfg("N", null, null, null, null, null, null, "Línea 1\nLínea 2", null, null);

        assertThat(validator.normalize(new SiteConfigDto(c, null, null, null)).cfg().ownerBio()).isEqualTo("Línea 1\nLínea 2");
    }

    @Test
    void rejectsDuplicateCategoryIds() {
        var in = new SiteConfigDto(cfg("N"), null,
                List.of(new Category("baby", "Baby", null), new Category("baby", "Otra", null)), List.of());

        assertThatThrownBy(() -> validator.normalize(in)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getCode()).isEqualTo("INVALID_SITE_CONFIG"));
    }

    @Test
    void rejectsDuplicateItemIds() {
        var in = new SiteConfigDto(cfg("N"), null, List.of(new Category("baby", "Baby", null)),
                List.of(item("x", "baby", "1", true), item("x", "baby", "2", true)));

        assertThatThrownBy(() -> validator.normalize(in)).isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsItemPointingToAMissingCategory() {
        var in = new SiteConfigDto(cfg("N"), null, List.of(new Category("baby", "Baby", null)),
                List.of(item("x", "no-existe", "1", true)));

        assertThatThrownBy(() -> validator.normalize(in)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getMessage()).contains("no-existe"));
    }

    @Test
    void publicViewHidesInactiveItems() {
        var in = new SiteConfigDto(cfg("N"), List.of(), List.of(new Category("baby", "Baby", null)),
                List.of(item("a", "baby", "1", true), item("b", "baby", "2", false)));

        assertThat(validator.normalize(in).onlyActiveItems().items()).extracting(Item::id).containsExactly("a");
    }
}
