package com.norinti.spring.app.catalogo.siteconfig.api;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.norinti.spring.app.catalogo.security.AuthenticatedUser;
import com.norinti.spring.app.catalogo.shared.exception.ApiException;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.ImageUploadResponse;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto;
import com.norinti.spring.app.catalogo.siteconfig.application.SiteConfigService;
import com.norinti.spring.app.catalogo.siteconfig.application.SiteConfigService.UploadedImage;
import com.norinti.spring.app.catalogo.siteconfig.application.Versioned;

import jakarta.validation.Valid;

/**
 * Configuración del sitio del cliente del usuario autenticado. El tenant NO viaja en la URL ni en el body:
 * sale del JWT, así que un usuario solo puede leer y escribir la configuración de SU cliente.
 */
@RestController
@RequestMapping("/api/v1/site-config")
public class SiteConfigController {

    private final SiteConfigService service;

    public SiteConfigController(SiteConfigService service) {
        this.service = service;
    }

    /** Devuelve la configuración completa para el panel de administración. La versión viaja en el header ETag. */
    @GetMapping
    public ResponseEntity<SiteConfigDto> get(@AuthenticationPrincipal AuthenticatedUser user) {
        return toResponse(service.get(user));
    }

    /**
     * Guarda (reemplaza) la configuración. Exige sesión válida.
     * Header opcional If-Match con la versión que cargaste (el ETag del GET): si alguien más guardó en medio,
     * responde 409 CONFIG_VERSION_CONFLICT en vez de pisar sus cambios.
     */
    @PutMapping
    public ResponseEntity<SiteConfigDto> save(@AuthenticationPrincipal AuthenticatedUser user,
                                              @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
                                              @Valid @RequestBody SiteConfigDto body) {
        return toResponse(service.save(user, body, parseVersion(ifMatch)));
    }

    /** Sube una imagen (multipart, campo "file"; JPEG/PNG/WEBP, máx. 5 MB). Guarda la "url" devuelta en el JSON. */
    @PostMapping(path = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImageUploadResponse uploadImage(@AuthenticationPrincipal AuthenticatedUser user,
                                           @RequestParam("file") MultipartFile file) {
        UploadedImage up = service.uploadImage(user, file);
        String path = "/api/v1/public/media/" + user.tenantId() + "/" + up.file();
        String url = ServletUriComponentsBuilder.fromCurrentContextPath().path(path).toUriString();
        return new ImageUploadResponse(up.file(), path, url, up.contentType(), up.sizeBytes());
    }

    @DeleteMapping("/images/{file}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteImage(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String file) {
        service.deleteImage(user, file);
    }

    private static ResponseEntity<SiteConfigDto> toResponse(Versioned<SiteConfigDto> v) {
        return ResponseEntity.ok().eTag(String.valueOf(v.version())).body(v.value());
    }

    /** Acepta 5, "5" o W/"5". Cualquier otra cosa es un error del cliente. */
    private static Long parseVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            return null;
        }
        String v = ifMatch.trim();
        if (v.startsWith("W/")) {
            v = v.substring(2);
        }
        v = v.replace("\"", "");
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IF_MATCH",
                    "El header If-Match debe ser la versión numérica que recibiste en el ETag.");
        }
    }
}
