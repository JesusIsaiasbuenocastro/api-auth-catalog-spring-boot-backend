package com.norinti.spring.app.catalogo.storage;

import java.util.Collection;

/**
 * Puerto de almacenamiento de imágenes. Hoy lo implementa S3ImageStorage; mañana podría ser
 * GCS, Cloudflare R2 o disco local en tests, sin tocar el módulo de catálogo.
 */
public interface ImageStorage {

    void put(String key, byte[] content, String contentType);

    /** URL desde la que el cliente puede ver la imagen (firmada y temporal, o pública vía CDN). */
    String urlFor(String key);

    /** Borra sin propagar errores (solo los registra): se usa en limpiezas y compensaciones. */
    void deleteQuietly(Collection<String> keys);

    default void deleteQuietly(String key) {
        deleteQuietly(java.util.List.of(key));
    }
}
