package com.norinti.spring.app.catalogo.siteconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Category;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Cfg;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Item;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

/** Valida las restricciones declaradas en el DTO (lo que @Valid aplica en el controlador). */
class SiteConfigDtoValidationTest {

    static ValidatorFactory factory;

    @BeforeAll
    static void init() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void close() {
        factory.close();
    }

    static Set<ConstraintViolation<SiteConfigDto>> validate(SiteConfigDto dto) {
        return factory.getValidator().validate(dto);
    }

    static Cfg cfg(String wa, String ig) {
        return new Cfg("Decolors", "tag", wa, ig, "", "", "Ana", "bio", "", "");
    }

    @Test
    void acceptsAValidConfig() {
        var dto = new SiteConfigDto(cfg("526670000000", "https://www.instagram.com/decolors_party"), List.of(),
                List.of(new Category("baby", "Baby", "🍼")),
                List.of(new Item("b1", "baby", "Baby Shower", "desc", new BigDecimal("2200"), true,
                        List.of("https://api.norinti.com/api/v1/public/media/1/x.jpg"))));

        assertThat(validate(dto)).isEmpty();
    }

    @Test
    void rejectsMissingCfg() {
        assertThat(validate(new SiteConfigDto(null, List.of(), List.of(), List.of()))).isNotEmpty();
    }

    @Test
    void rejectsWhatsappWithLettersOrSymbols() {
        assertThat(validate(new SiteConfigDto(cfg("+52 667-000", ""), null, null, null))).isNotEmpty();
    }

    @Test
    void rejectsDangerousUrlSchemes() {
        assertThat(validate(new SiteConfigDto(cfg("", "javascript:alert(1)"), null, null, null))).isNotEmpty();
        var data = new Cfg("N", "", "", "", "", "", "", "", "data:image/png;base64,AAAA", "");
        assertThat(validate(new SiteConfigDto(data, null, null, null))).isNotEmpty();
    }

    @Test
    void rejectsNegativePriceAndTooManyDecimals() {
        var cats = List.of(new Category("baby", "Baby", null));
        var negative = new SiteConfigDto(cfg("", ""), null, cats,
                List.of(new Item("a", "baby", "N", null, new BigDecimal("-1"), true, null)));
        var decimals = new SiteConfigDto(cfg("", ""), null, cats,
                List.of(new Item("a", "baby", "N", null, new BigDecimal("1.999"), true, null)));

        assertThat(validate(negative)).isNotEmpty();
        assertThat(validate(decimals)).isNotEmpty();
    }

    @Test
    void rejectsInvalidCategoryIdAndTooManyImages() {
        var badCat = new SiteConfigDto(cfg("", ""), null, List.of(new Category("Con Espacios!", "X", null)), null);
        var manyImgs = new SiteConfigDto(cfg("", ""), null, List.of(new Category("baby", "B", null)),
                List.of(new Item("a", "baby", "N", null, BigDecimal.ONE, true,
                        java.util.Collections.nCopies(11, "https://x.com/a.jpg"))));

        assertThat(validate(badCat)).isNotEmpty();
        assertThat(validate(manyImgs)).isNotEmpty();
    }
}
