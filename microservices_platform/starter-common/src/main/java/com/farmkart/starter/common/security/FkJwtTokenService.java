package com.farmkart.starter.common.security;

import com.farmkart.starter.common.enums.UserRoleEnum;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

/**
 * Shared JWT validation/creation used by farm-kart-app (issuer) and all microservices (validators).
 */
@Component
public class FkJwtTokenService {

    /**
     * A legitimate FarmKart HS256 token is well under 1 KB; anything larger is
     * rejected before it reaches the jjwt parser. Guards against oversized or
     * compressed-payload tokens (CVE-2026-142242 class: JWE decompression
     * bombs — we only ever parse signed JWS, never encrypted JWE, and this
     * cap bounds parser input regardless of library behavior).
     */
    static final int MAX_TOKEN_LENGTH = 4096;

    private final SecretKey secretKey;
    private final long accessTokenExpiryMinutes;

    public FkJwtTokenService(
            @Value("${farmkart.jwt.secret:change-me-in-production-use-at-least-256-bits-secret-key-here}") String secret,
            @Value("${farmkart.jwt.access-token-expiry-minutes:15}") long accessTokenExpiryMinutes) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpiryMinutes = accessTokenExpiryMinutes;
    }

    public String generateAccessToken(Long userId, UserRoleEnum role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(userId))
                .claim("role", role != null ? role.name() : UserRoleEnum.BUYER.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenExpiryMinutes, ChronoUnit.MINUTES)))
                .signWith(secretKey)
                .compact();
    }

    public FkJwtClaims parse(String token) {
        if (token == null || token.length() > MAX_TOKEN_LENGTH) {
            throw new MalformedJwtException("JWT missing or exceeds maximum allowed length");
        }
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Long userId = Long.parseLong(claims.getSubject());
        UserRoleEnum role = UserRoleEnum.resolve(claims.get("role", String.class));
        return new FkJwtClaims(
                userId,
                role != null ? role : UserRoleEnum.BUYER,
                claims.getId(),
                claims.getIssuedAt() != null ? claims.getIssuedAt().toInstant() : null,
                claims.getExpiration() != null ? claims.getExpiration().toInstant() : null);
    }
}
