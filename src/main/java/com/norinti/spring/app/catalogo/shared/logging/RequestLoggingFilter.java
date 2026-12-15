package com.norinti.spring.app.catalogo.shared.logging;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Primer filtro de la cadena. Para cada petición:
 *  - Toma el X-Request-Id entrante (Heroku lo inyecta en su router) o genera uno.
 *  - Lo pone en el MDC (aparece en TODOS los logs de esa petición) y en la respuesta.
 *  - Escribe una línea de access-log con método, ruta, status y duración.
 * No registra query string, headers ni body para no filtrar tokens ni datos personales.
 * El userId y el tenantId los agrega JwtAuthenticationFilter al MDC cuando el token es válido
 * (así puedes filtrar en tus logs todo lo que ocurrió para un cliente concreto).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String MDC_REQUEST_ID = "requestId";
    public static final String MDC_USER_ID = "userId";
    public static final String MDC_TENANT_ID = "tenantId";

    private static final Pattern VALID_REQUEST_ID = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");
    private static final Logger accessLog = LoggerFactory.getLogger("http.access");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String incoming = request.getHeader(REQUEST_ID_HEADER);
        String requestId = (incoming != null && VALID_REQUEST_ID.matcher(incoming).matches())
                ? incoming : UUID.randomUUID().toString();

        MDC.put(MDC_REQUEST_ID, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        long start = System.nanoTime();

        try {
            chain.doFilter(request, response);
        } finally {
            long millis = (System.nanoTime() - start) / 1_000_000;
            String path = request.getRequestURI();
            int status = response.getStatus();
            if (!path.startsWith("/actuator/health")) { // evita ruido de health-checks
                if (status >= 500) {
                    accessLog.warn("{} {} -> {} ({} ms)", request.getMethod(), path, status, millis);
                } else {
                    accessLog.info("{} {} -> {} ({} ms)", request.getMethod(), path, status, millis);
                }
            }
            MDC.remove(MDC_REQUEST_ID);
            MDC.remove(MDC_USER_ID);
            MDC.remove(MDC_TENANT_ID);
        }
    }
}
