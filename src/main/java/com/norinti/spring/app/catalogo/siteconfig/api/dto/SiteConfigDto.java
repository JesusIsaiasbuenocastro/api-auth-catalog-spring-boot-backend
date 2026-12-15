package com.norinti.spring.app.catalogo.siteconfig.api.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Configuración completa del sitio de UN cliente (tenant). Es el JSON que el front guarda y recupera:
 * { cfg: {...}, why: [...], cats: [...], items: [...] }.
 *
 * Es TIPADO a propósito: solo los campos declarados aquí se guardan; cualquier otro (por ejemplo el antiguo
 * "pass" del prototipo) se descarta al deserializar. Así el JSON no puede crecer sin control ni colar datos.
 * Para añadir un campo nuevo: agrégalo al record correspondiente (con su validación) y listo.
 */
public record SiteConfigDto(
        @NotNull(message = "Falta la sección 'cfg'.") @Valid Cfg cfg,
        @Size(max = 10, message = "'why' admite máximo 10 elementos.") List<@Valid Why> why,
        @Size(max = 50, message = "'cats' admite máximo 50 categorías.") List<@Valid Category> cats,
        @Size(max = 500, message = "'items' admite máximo 500 elementos.") List<@Valid Item> items) {

    /** Vacío o URL http(s) sin espacios. Rechaza data:, javascript:, etc. */
    public static final String URL_OR_EMPTY = "^$|^https?://\\S{1,2000}$";
    public static final String SLUG = "^[a-z0-9][a-z0-9-]{0,39}$";

    public record Cfg(
            @NotBlank(message = "El nombre del negocio es obligatorio.")
            @Size(max = 120, message = "El nombre admite máximo 120 caracteres.") String name,
            @Size(max = 200, message = "El eslogan admite máximo 200 caracteres.") String tag,
            @Pattern(regexp = "^$|^[0-9]{8,15}$", message = "El WhatsApp debe llevar solo dígitos con código de país (8 a 15).") String wa,
            @Pattern(regexp = URL_OR_EMPTY, message = "Instagram debe ser una URL http(s).") String ig,
            @Pattern(regexp = URL_OR_EMPTY, message = "Facebook debe ser una URL http(s).") String fb,
            @Pattern(regexp = URL_OR_EMPTY, message = "TikTok debe ser una URL http(s).") String tt,
            @Size(max = 120, message = "El nombre del responsable admite máximo 120 caracteres.") String owner,
            @Size(max = 2000, message = "La biografía admite máximo 2000 caracteres.") String ownerBio,
            @Pattern(regexp = URL_OR_EMPTY, message = "heroImg debe ser una URL http(s).") String heroImg,
            @Pattern(regexp = URL_OR_EMPTY, message = "aboutImg debe ser una URL http(s).") String aboutImg) {
    }

    public record Why(
            @Size(max = 16, message = "El emoji admite máximo 16 caracteres.") String e,
            @NotBlank(message = "El texto es obligatorio.") @Size(max = 200, message = "El texto admite máximo 200 caracteres.") String t) {
    }

    public record Category(
            @NotBlank(message = "El id de la categoría es obligatorio.")
            @Pattern(regexp = SLUG, message = "El id de categoría usa minúsculas, números y guiones (máx. 40).") String id,
            @NotBlank(message = "El nombre de la categoría es obligatorio.")
            @Size(max = 80, message = "El nombre de la categoría admite máximo 80 caracteres.") String name,
            @Size(max = 16, message = "El emoji admite máximo 16 caracteres.") String emoji) {
    }

    public record Item(
            @NotBlank(message = "El id del producto es obligatorio.")
            @Pattern(regexp = "^[A-Za-z0-9_-]{1,40}$", message = "El id del producto usa letras, números, guion y guion bajo (máx. 40).") String id,
            @NotBlank(message = "La categoría del producto es obligatoria.")
            @Pattern(regexp = SLUG, message = "La categoría del producto no es un id válido.") String cat,
            @NotBlank(message = "El nombre del producto es obligatorio.")
            @Size(max = 150, message = "El nombre del producto admite máximo 150 caracteres.") String name,
            @Size(max = 2000, message = "La descripción admite máximo 2000 caracteres.") String desc,
            @NotNull(message = "El precio es obligatorio.")
            @DecimalMin(value = "0.00", message = "El precio no puede ser negativo.")
            @Digits(integer = 10, fraction = 2, message = "El precio admite hasta 10 enteros y 2 decimales.") BigDecimal price,
            Boolean active,
            @Size(max = 5, message = "Cada producto/categoría admite máximo 5 imágenes.")
                List<
                @Pattern(
                        regexp = "^https?://.+$",
                        message = "Cada imagen debe contener una URL HTTP o HTTPS válida."
                )
                String> imgs) {
                }

    /** Configuración inicial de un cliente que todavía no ha guardado nada. */
    public static SiteConfigDto empty(String businessName) {
        return new SiteConfigDto(
                new Cfg(businessName == null ? "" : businessName, "", "", "", "", "", "", "", "", ""),
                List.of(), List.of(), List.of());
    }

    /** Vista pública: sin los productos desactivados. */
    public SiteConfigDto onlyActiveItems() {
        List<Item> visible = items == null ? List.of()
                : items.stream().filter(i -> !Boolean.FALSE.equals(i.active())).toList();
        return new SiteConfigDto(cfg, why, cats, visible);
    }
}
