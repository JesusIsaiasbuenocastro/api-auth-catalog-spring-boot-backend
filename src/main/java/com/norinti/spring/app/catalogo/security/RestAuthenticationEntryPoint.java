package com.norinti.spring.app.catalogo.security;

import java.io.IOException;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 401: sin token, token inválido o expirado. */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        SecurityErrorWriter.write(response, 401, "Unauthorized", "UNAUTHORIZED",
                "Autenticación requerida o token inválido/expirado.");
    }
}
