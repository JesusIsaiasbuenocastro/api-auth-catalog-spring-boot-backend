package com.norinti.spring.app.catalogo.storage;

/** Imagen ya validada, lista para subir. */
public record ValidatedImage(byte[] bytes, ImageType type) {
    public long size() {
        return bytes.length;
    }
}
