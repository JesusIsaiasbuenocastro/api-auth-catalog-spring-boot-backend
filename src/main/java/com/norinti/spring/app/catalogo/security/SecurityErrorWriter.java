package com.norinti.spring.app.catalogo.security;

import java.io.IOException;

import org.slf4j.MDC;

import com.norinti.spring.app.catalogo.shared.logging.RequestLoggingFilter;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Escribe errores 401/403 con el mismo formato JSON que GlobalExceptionHandler.
 * Estos errores ocurren en la cadena de filtros, ANTES de llegar a los controladores,
 * por eso @RestControllerAdvice no los alcanza. Todos los textos son constantes (sin input del usuario).
 */
final class SecurityErrorWriter {

    private SecurityErrorWriter() {
    }

    static void write(HttpServletResponse response, int status, String title, String code, String detail)
            throws IOException {
        String requestId = MDC.get(RequestLoggingFilter.MDC_REQUEST_ID);
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + title + "\",\"status\":" + status
                + ",\"detail\":\"" + detail + "\",\"code\":\"" + code + "\""
                + (requestId != null ? ",\"requestId\":\"" + requestId + "\"" : "") + "}");
    }
}
