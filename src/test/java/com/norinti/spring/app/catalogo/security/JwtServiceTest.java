package com.norinti.spring.app.catalogo.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import io.jsonwebtoken.JwtException;

class JwtServiceTest {

    private static String secret(int fill) {
        byte[] key = new byte[48];
        Arrays.fill(key, (byte) fill);
        return Base64.getEncoder().encodeToString(key);
    }

    private static JwtService service(int fill, long minutes) {
        return new JwtService(new JwtProperties(secret(fill), minutes, "test-issuer"));
    }

    @Test
    void roundTripPreservesIdentityAndRole() {
        JwtService jwt = service(7, 60);

        String token = jwt.generateToken(42L, 7L, "ana", Role.ADMIN);
        AuthenticatedUser user = jwt.parse(token);

        assertThat(user.id()).isEqualTo(42L);
        assertThat(user.tenantId()).isEqualTo(7L);
        assertThat(user.username()).isEqualTo("ana");
        assertThat(user.role()).isEqualTo(Role.ADMIN);
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        String token = service(1, 60).generateToken(1L, 1L, "ana", Role.USER);

        assertThatThrownBy(() -> service(2, 60).parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwt = service(7, -5); // ya nace expirado (más allá de la tolerancia de reloj)
        String token = jwt.generateToken(1L, 1L, "ana", Role.USER);

        assertThatThrownBy(() -> jwt.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> service(7, 60).parse("no-es-un-jwt")).isInstanceOf(JwtException.class);
    }

    @Test
    void failsFastWhenSecretIsTooShort() {
        String shortSecret = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new JwtService(new JwtProperties(shortSecret, 60, "x")))
                .isInstanceOf(IllegalStateException.class);
    }
}
