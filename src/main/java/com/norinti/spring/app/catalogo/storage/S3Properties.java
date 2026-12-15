package com.norinti.spring.app.catalogo.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

/**
 * app.storage.s3.*
 * - En producción (Heroku) las credenciales vienen de AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY (cadena por defecto del SDK).
 * - accessKey/secretKey solo se usan en local (MinIO). endpoint vacío = AWS real.
 * - publicBaseUrl: si defines un CDN (CloudFront) delante del bucket, las URLs salen de ahí en vez de ser firmadas.
 */
@Validated
@ConfigurationProperties(prefix = "app.storage.s3")
public record S3Properties(
        @NotBlank String bucket,
        @DefaultValue("us-east-1") String region,
        String endpoint,
        @DefaultValue("false") boolean pathStyle,
        String accessKey,
        String secretKey,
        @DefaultValue("15") long presignTtlMinutes,
        String publicBaseUrl) {
}
