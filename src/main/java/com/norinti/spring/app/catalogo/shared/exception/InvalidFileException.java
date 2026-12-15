package com.norinti.spring.app.catalogo.shared.exception;

import org.springframework.http.HttpStatus;

public class InvalidFileException extends ApiException {
    public InvalidFileException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_FILE", message);
    }
}
