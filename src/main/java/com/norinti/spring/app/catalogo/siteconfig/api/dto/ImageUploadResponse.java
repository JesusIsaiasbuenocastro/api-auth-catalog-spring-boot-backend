package com.norinti.spring.app.catalogo.siteconfig.api.dto;

/**
 * Resultado de subir una imagen. Guarda en el JSON (heroImg, aboutImg, items[].imgs[]) el valor de "url":
 * es ESTABLE (no caduca) porque redirige a una URL firmada de S3 al momento de abrirse.
 * "file" sirve para borrarla después (DELETE /site-config/images/{file}).
 */
public record ImageUploadResponse(String file, String path, String url, String contentType, long sizeBytes) {
}
