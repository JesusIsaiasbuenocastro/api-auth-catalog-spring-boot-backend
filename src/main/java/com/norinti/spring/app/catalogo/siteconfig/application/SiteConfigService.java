package com.norinti.spring.app.catalogo.siteconfig.application;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.norinti.spring.app.catalogo.security.AuthenticatedUser;
import com.norinti.spring.app.catalogo.shared.exception.ApiException;
import com.norinti.spring.app.catalogo.shared.exception.ResourceNotFoundException;
import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto;
import com.norinti.spring.app.catalogo.siteconfig.infrastructure.JsonCodec;
import com.norinti.spring.app.catalogo.siteconfig.infrastructure.SiteConfigRepository;
import com.norinti.spring.app.catalogo.storage.ImageStorage;
import com.norinti.spring.app.catalogo.storage.ImageValidator;
import com.norinti.spring.app.catalogo.storage.ValidatedImage;
import com.norinti.spring.app.catalogo.tenant.application.TenantService;
import com.norinti.spring.app.catalogo.tenant.application.TenantView;
import com.norinti.spring.app.catalogo.user.application.SessionInfo;
import com.norinti.spring.app.catalogo.user.application.SessionService;

/**
 * Configuración JSON por cliente (tenant). REGLAS:
 *  1) El tenant sale SIEMPRE del JWT (AuthenticatedUser.tenantId), nunca de la petición.
 *  2) Todo acceso autenticado revalida la sesión contra la BD (usuario habilitado, mismo cliente, cliente activo).
 *  3) Lo que llega se valida, se normaliza y se re-serializa desde el modelo tipado: solo se guarda lo declarado.
 */
@Service
public class SiteConfigService {

    private static final Logger log = LoggerFactory.getLogger(SiteConfigService.class);
    private static final Logger audit = LoggerFactory.getLogger("audit");

    /** Nombre de archivo que generamos nosotros (uuid.ext). Cualquier otra cosa se rechaza (anti path-traversal). */
    public static final Pattern MEDIA_FILE =
            Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)$");

    private final SiteConfigRepository repository;
    private final JsonCodec json;
    private final SiteConfigValidator validator;
    private final SessionService sessions;
    private final TenantService tenants;
    private final ImageStorage storage;
    private final ImageValidator imageValidator;
    private final long maxBytes;

    public SiteConfigService(SiteConfigRepository repository, JsonCodec json, SiteConfigValidator validator,
                             SessionService sessions, TenantService tenants, ImageStorage storage,
                             ImageValidator imageValidator,
                             @Value("${app.site-config.max-bytes:262144}") long maxBytes) {
        this.repository = repository;
        this.json = json;
        this.validator = validator;
        this.sessions = sessions;
        this.tenants = tenants;
        this.storage = storage;
        this.imageValidator = imageValidator;
        this.maxBytes = maxBytes;
    }

    /** Configuración completa (incluye productos inactivos) del cliente del usuario autenticado. */
    public Versioned<SiteConfigDto> get(AuthenticatedUser principal) {
        SessionInfo session = sessions.validate(principal);
        return repository.find(principal.tenantId())
                .map(row -> new Versioned<>(json.fromJson(row.json(), SiteConfigDto.class), row.version()))
                .orElseGet(() -> new Versioned<>(SiteConfigDto.empty(session.tenant().name()), 0L));
    }

    /**
     * Guarda (reemplaza) la configuración del cliente del usuario autenticado.
     * @param expectedVersion versión que el cliente cargó (If-Match); null = sin control de concurrencia
     */
    public Versioned<SiteConfigDto> save(AuthenticatedUser principal, SiteConfigDto input, Long expectedVersion) {
        sessions.validate(principal); // SESIÓN VIGENTE: lo primero, antes de tocar nada

        SiteConfigDto clean = validator.normalize(input);
        String document = json.toJson(clean);
        int size = document.getBytes(StandardCharsets.UTF_8).length;
        if (size > maxBytes) {
            throw new ApiException(HttpStatusCode.valueOf(413), "CONFIG_TOO_LARGE",
                    "La configuración pesa " + size / 1024 + " KB y el máximo es " + maxBytes / 1024 + " KB. "
                            + "Sube las imágenes por /site-config/images y guarda solo sus URLs.");
        }

        long version = repository.upsert(principal.tenantId(), document, principal.id(), expectedVersion);
        audit.info("audit event=site_config.saved tenant={} user={} version={} bytes={}",
                principal.tenantId(), principal.id(), version, size);
        return new Versioned<>(clean, version);
    }

    /** Lectura PÚBLICA por código de cliente: sin sesión, solo productos activos, solo clientes habilitados. */
    public SiteConfigDto getPublic(String tenantCode) {
        TenantView tenant = tenants.findByCode(tenantCode)
                .filter(TenantView::enabled)
                .orElseThrow(() -> new ResourceNotFoundException("Sitio no encontrado."));
        return repository.find(tenant.id())
                .map(row -> json.fromJson(row.json(), SiteConfigDto.class).onlyActiveItems())
                .orElseThrow(() -> new ResourceNotFoundException("Este sitio aún no tiene configuración publicada."));
    }

    // ---------------- Imágenes (S3) ----------------

    public record UploadedImage(String file, String contentType, long sizeBytes) {
    }

    /** Sube una imagen a S3 bajo sites/{tenantId}/. Devuelve el nombre de archivo generado. */
    public UploadedImage uploadImage(AuthenticatedUser principal, MultipartFile file) {
        sessions.validate(principal);
        ValidatedImage image = imageValidator.validate(file); // tamaño y tipo REAL (magic bytes)
        String name = UUID.randomUUID() + "." + image.type().extension();
        storage.put(keyOf(principal.tenantId(), name), image.bytes(), image.type().contentType());
        log.info("Imagen de sitio subida tenant={} file={} bytes={}", principal.tenantId(), name, image.size());
        return new UploadedImage(name, image.type().contentType(), image.size());
    }

    /** Borra una imagen del cliente. La key se arma con el tenant del JWT: no se puede borrar la de otro cliente. */
    public void deleteImage(AuthenticatedUser principal, String file) {
        sessions.validate(principal);
        requireValidFile(file);
        storage.deleteQuietly(keyOf(principal.tenantId(), file));
    }

    /** URL de descarga de una imagen pública de un cliente habilitado (la usa el redirect de /public/media). */
    public String publicImageUrl(Long tenantId, String file) {
        requireValidFile(file);
        TenantView tenant = tenants.getById(tenantId);
        if (!tenant.enabled()) {
            throw new ResourceNotFoundException("Imagen no encontrada.");
        }
        return storage.urlFor(keyOf(tenantId, file));
    }

    private static void requireValidFile(String file) {
        if (file == null || !MEDIA_FILE.matcher(file).matches()) {
            throw new ResourceNotFoundException("Imagen no encontrada.");
        }
    }

    private static String keyOf(Long tenantId, String file) {
        return "sites/" + tenantId + "/" + file;
    }
}
