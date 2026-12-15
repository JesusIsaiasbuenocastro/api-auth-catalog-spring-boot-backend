package com.norinti.spring.app.catalogo.shared.exception;

import org.springframework.http.HttpStatus;

/** Falla del almacenamiento externo (S3). 502: el problema está aguas arriba, no en la petición. */
public class StorageException extends ApiException {
    public StorageException(String message, Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, "STORAGE_ERROR", message, cause);
    }
}
