package com.norinti.spring.app.catalogo.storage;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.norinti.spring.app.catalogo.shared.exception.StorageException;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Component
public class S3ImageStorage implements ImageStorage {

    private static final Logger log = LoggerFactory.getLogger(S3ImageStorage.class);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final S3Properties props;

    public S3ImageStorage(S3Client s3, S3Presigner presigner, S3Properties props) {
        this.s3 = s3;
        this.presigner = presigner;
        this.props = props;
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        try {
            s3.putObject(PutObjectRequest.builder()
                            .bucket(props.bucket())
                            .key(key)
                            .contentType(contentType)
                            .contentLength((long) content.length)
                            // La key lleva un UUID: el contenido de una key nunca cambia, se puede cachear mucho tiempo.
                            .cacheControl("max-age=31536000, immutable")
                            .build(),
                    RequestBody.fromBytes(content));
            log.info("Imagen subida a S3 key={} bytes={}", key, content.length);
        } catch (SdkException e) {
            log.error("Fallo al subir a S3 key={}", key, e);
            throw new StorageException("No se pudo guardar la imagen. Intenta de nuevo.", e);
        }
    }

    @Override
    public String urlFor(String key) {
        if (StringUtils.hasText(props.publicBaseUrl())) {
            String base = props.publicBaseUrl().endsWith("/")
                    ? props.publicBaseUrl().substring(0, props.publicBaseUrl().length() - 1)
                    : props.publicBaseUrl();
            return base + "/" + key;
        }
        try {
            return presigner.presignGetObject(GetObjectPresignRequest.builder()
                            .signatureDuration(Duration.ofMinutes(props.presignTtlMinutes()))
                            .getObjectRequest(GetObjectRequest.builder().bucket(props.bucket()).key(key).build())
                            .build())
                    .url().toString();
        } catch (SdkException e) {
            log.error("No se pudo firmar URL de S3 key={}", key, e);
            throw new StorageException("No se pudo generar la URL de la imagen.", e);
        }
    }

    @Override
    public void deleteQuietly(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        try {
            List<ObjectIdentifier> ids = keys.stream()
                    .map(k -> ObjectIdentifier.builder().key(k).build())
                    .toList();
            s3.deleteObjects(DeleteObjectsRequest.builder()
                    .bucket(props.bucket())
                    .delete(Delete.builder().objects(ids).build())
                    .build());
            log.info("Eliminados {} objetos de S3", ids.size());
        } catch (SdkException e) {
            // Un objeto huérfano en S3 es barato; fallar la petición del usuario por eso no vale la pena.
            log.warn("No se pudieron eliminar objetos de S3 keys={}", keys, e);
        }
    }
}
