package com.norinti.spring.app.catalogo.storage;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.norinti.spring.app.catalogo.shared.exception.ApiException;
import com.norinti.spring.app.catalogo.shared.exception.InvalidFileException;

@Component
public class ImageValidator {

    private final long maxBytes;

    public ImageValidator(@Value("${app.storage.max-image-bytes:5242880}") long maxBytes) {
        this.maxBytes = maxBytes;
    }

    public ValidatedImage validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Debes enviar una imagen en el campo 'file'.");
        }
        if (file.getSize() > maxBytes) {
            throw tooLarge();
        }
        byte[] bytes;
        try {
            bytes = file.getBytes(); // máx. 5 MB: aceptable en memoria
        } catch (IOException e) {
            throw new InvalidFileException("No se pudo leer el archivo enviado.");
        }
        if (bytes.length > maxBytes) {
            throw tooLarge();
        }
        ImageType type = ImageType.detect(bytes).orElseThrow(() -> new ApiException(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_FILE_TYPE",
                "Formato no permitido. Usa JPEG, PNG o WEBP."));
        return new ValidatedImage(bytes, type);
    }

    private ApiException tooLarge() {
        return new ApiException(HttpStatusCode.valueOf(413), "FILE_TOO_LARGE",
                "La imagen excede el máximo de " + (maxBytes / (1024 * 1024)) + " MB.");
    }
}
