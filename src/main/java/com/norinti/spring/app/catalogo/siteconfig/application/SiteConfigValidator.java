package com.norinti.spring.app.catalogo.siteconfig.application;

import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.norinti.spring.app.catalogo.shared.exception.ApiException;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Category;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Cfg;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Item;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto.Why;

/**
 * Lo que Bean Validation no cubre: coherencia entre secciones (ids únicos, producto -> categoría existente)
 * y normalización (sin nulos, sin caracteres de control, precio con 2 decimales).
 * Quitar los caracteres de control no es cosmético: PostgreSQL JSONB rechaza el carácter NUL (\u0000) y
 * eso terminaría en un error 500.
 */
@Component
public class SiteConfigValidator {

    public SiteConfigDto normalize(SiteConfigDto in) {
        Cfg c = in.cfg();
        Cfg cfg = new Cfg(clean(c.name()), clean(c.tag()), clean(c.wa()), clean(c.ig()), clean(c.fb()), clean(c.tt()),
                clean(c.owner()), clean(c.ownerBio()), clean(c.heroImg()), clean(c.aboutImg()));

        List<Why> why = orEmpty(in.why()).stream().map(w -> new Why(clean(w.e()), clean(w.t()))).toList();
        List<Category> cats = orEmpty(in.cats()).stream()
                .map(k -> new Category(clean(k.id()), clean(k.name()), clean(k.emoji()))).toList();
        List<Item> items = orEmpty(in.items()).stream().map(SiteConfigValidator::normalizeItem).toList();

        Set<String> catIds = new HashSet<>();
        for (Category k : cats) {
            if (!catIds.add(k.id())) {
                throw invalid("La categoría '" + k.id() + "' está repetida.");
            }
        }
        Set<String> itemIds = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (!itemIds.add(it.id())) {
                throw invalid("El producto con id '" + it.id() + "' está repetido.");
            }
            if (!catIds.contains(it.cat())) {
                throw invalid("items[" + i + "].cat = '" + it.cat() + "' no existe en 'cats'.");
            }
        }
        return new SiteConfigDto(cfg, why, cats, items);
    }

    private static Item normalizeItem(Item it) {
        List<String> imgs = orEmpty(it.imgs()).stream().map(SiteConfigValidator::clean).toList();
        return new Item(clean(it.id()), clean(it.cat()), clean(it.name()), clean(it.desc()),
                it.price().setScale(2, RoundingMode.HALF_UP), it.active() == null || it.active(), imgs);
    }

    /** null -> "", quita caracteres de control (menos salto de línea, retorno y tabulador) y recorta espacios. */
    static String clean(String s) {
        if (s == null) {
            return "";
        }
        return s.replaceAll("[\\p{Cc}&&[^\\n\\r\\t]]", "").trim();
    }

    private static <T> List<T> orEmpty(List<T> l) {
        return l == null ? List.of() : l;
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SITE_CONFIG", message);
    }
}
