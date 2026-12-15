package com.norinti.spring.app.catalogo.security;

import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

/** Genera y valida tokens JWT (HMAC). Claims: sub=username, uid=id, tid=tenantId, role=ADMIN|USER, iss, iat, exp. */
@Component
public class JwtService {

    private static final String CLAIM_USER_ID = "uid";
    private static final String CLAIM_TENANT_ID = "tid";
    private static final String CLAIM_ROLE = "role";
    private static final int MIN_KEY_BYTES = 32; // 256 bits

    private final SecretKey key;
    private final long expirationMinutes;
    private final String issuer;

    public JwtService(JwtProperties props) {
        byte[] keyBytes = Decoders.BASE64.decode(props.secret());
        if (keyBytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "security.jwt.secret debe ser Base64 de al menos 32 bytes (openssl rand -base64 48).");
        }
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.expirationMinutes = props.expirationMinutes();
        this.issuer = props.issuer();
    }

    public String generateToken(Long userId, Long tenantId, String username, Role role) {
        Date now = new Date();
        Date expiresAt = new Date(now.getTime() + expirationSeconds() * 1000);
        return Jwts.builder()
                .issuer(issuer)
                .subject(username)
                .claim(CLAIM_USER_ID, userId)
                .claim(CLAIM_TENANT_ID, tenantId)
                .claim(CLAIM_ROLE, role.name())
                .issuedAt(now)
                .expiration(expiresAt)
                .signWith(key)
                .compact();
    }

    public long expirationSeconds() {
        return expirationMinutes * 60;
    }

    /**
     * Valida firma, emisor y expiración.
     * @throws JwtException si el token es inválido/expirado; @throws IllegalArgumentException si el contenido es inconsistente
     */
    public AuthenticatedUser parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .clockSkewSeconds(30)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Object uid = claims.get(CLAIM_USER_ID);
        Object tid = claims.get(CLAIM_TENANT_ID);
        Object role = claims.get(CLAIM_ROLE);
        if (!(uid instanceof Number number) || !(tid instanceof Number tenant) || role == null
                || claims.getSubject() == null) {
            throw new IllegalArgumentException("Token sin claims requeridos");
        }
        return new AuthenticatedUser(number.longValue(), tenant.longValue(), claims.getSubject(),
                Role.valueOf(role.toString()));
    }
}
