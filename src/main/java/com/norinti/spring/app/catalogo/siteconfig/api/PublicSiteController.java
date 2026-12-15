package com.norinti.spring.app.catalogo.siteconfig.api;

import java.net.URI;
import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto;
import com.norinti.spring.app.catalogo.siteconfig.application.SiteConfigService;

/**
 * Lectura PÚBLICA (sin sesión) para la página pública de cada cliente. Solo lectura: nunca expone productos
 * desactivados ni datos de otros clientes. Permitido en SecurityConfig (GET /api/v1/public/**).
 */
@RestController
@RequestMapping("/api/v1/public")
public class PublicSiteController {

    private final SiteConfigService service;

    public PublicSiteController(SiteConfigService service) {
        this.service = service;
    }

    /** Configuración publicada del cliente identificado por su código (p. ej. "decolors-party"). */
    @GetMapping("/sites/{tenantCode}")
    public ResponseEntity<SiteConfigDto> site(@PathVariable String tenantCode) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                .body(service.getPublic(tenantCode));
    }

    /**
     * URL estable de imagen: redirige (302) a una URL firmada y temporal de S3 (o a tu CDN). Así el JSON guarda
     * una URL que no caduca aunque el bucket sea privado.
     */
    @GetMapping("/media/{tenantId}/{file}")
    public ResponseEntity<Void> media(@PathVariable Long tenantId, @PathVariable String file) {
        String target = service.publicImageUrl(tenantId, file);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(target))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .build();
    }
}
