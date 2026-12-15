package com.norinti.spring.app.catalogo.shared.exception;

import org.springframework.http.HttpStatusCode;

/** Regla de negocio violada (422): la petición es válida pero no se puede ejecutar. */
public class BusinessRuleException extends ApiException {
    public BusinessRuleException(String message, String code) {
        super(HttpStatusCode.valueOf(422), code, message);
    }
}
