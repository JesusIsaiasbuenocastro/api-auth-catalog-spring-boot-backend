package com.norinti.spring.app.catalogo.siteconfig.infrastructure;

import org.springframework.stereotype.Component;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Único punto del proyecto que usa Jackson directamente (objeto <-> texto JSON para la columna JSONB).
 * Usa Jackson 3 (el predeterminado de Spring Boot 4: paquete tools.jackson). Si tu proyecto estuviera en Jackson 2,
 * solo hay que cambiar los dos imports por com.fasterxml.jackson.databind.* (y manejar la excepción comprobada).
 */
@Component
public class JsonCodec {

    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public String toJson(Object value) {
        return mapper.writeValueAsString(value);
    }

    public <T> T fromJson(String json, Class<T> type) {
        return mapper.readValue(json, type);
    }
}
