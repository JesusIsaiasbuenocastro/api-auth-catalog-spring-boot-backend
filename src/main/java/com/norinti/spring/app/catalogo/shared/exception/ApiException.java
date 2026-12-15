package com.norinti.spring.app.catalogo.shared.exception;

import org.springframework.http.HttpStatusCode;

/**
 * Excepción base de negocio/API. Cada una lleva su status HTTP y un código estable
 * ("USERNAME_TAKEN", "NOT_FOUND"...) que el front puede usar para mostrar mensajes o traducir.
 */
public class ApiException extends RuntimeException {

    private final HttpStatusCode status;
    private final String code;

    public ApiException(HttpStatusCode status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public ApiException(HttpStatusCode status, String code, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
    }

    public HttpStatusCode getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
