package com.farmkart.starter.common.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Redis-backed revocation list.
 *
 * <ul>
 *   <li>{@code jwt:revoked:{jti}} — one revoked token, TTL = remaining token lifetime</li>
 *   <li>{@code jwt:revoked-after:{userId}} — epoch seconds; tokens issued at or before it are rejected,
 *       TTL = access-token lifetime (older tokens have expired by then)</li>
 * </ul>
 *
 * <p>If Redis is unreachable the check <b>fails open</b> by default (API stays up, revocation is
 * temporarily not enforced, the error is logged). Set {@code farmkart.jwt.revocation.fail-closed=true}
 * to reject all tokens while Redis is down instead.
 */
@Component
@ConditionalOnClass(name = "org.springframework.data.redis.core.StringRedisTemplate")
public class RedisTokenRevocationService implements FkTokenRevocationService {

    private static final Logger log = LoggerFactory.getLogger(RedisTokenRevocationService.class);
    static final String TOKEN_PREFIX = "jwt:revoked:";
    static final String USER_PREFIX = "jwt:revoked-after:";

    private final StringRedisTemplate redis;
    private final Duration accessTokenTtl;
    private final boolean failClosed;

    public RedisTokenRevocationService(
            ObjectProvider<StringRedisTemplate> redisProvider,
            @Value("${farmkart.jwt.access-token-expiry-minutes:15}") long accessTokenExpiryMinutes,
            @Value("${farmkart.jwt.revocation.fail-closed:false}") boolean failClosed) {
        this.redis = redisProvider.getIfAvailable();
        // +1 minute covers clock skew between services
        this.accessTokenTtl = Duration.ofMinutes(accessTokenExpiryMinutes + 1);
        this.failClosed = failClosed;
    }

    @Override
    public void revokeToken(String jti, Instant expiresAt) {
        if (redis == null || jti == null) {
            return;
        }
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            return; // already expired, nothing to deny
        }
        redis.opsForValue().set(TOKEN_PREFIX + jti, "1", ttl);
    }

    @Override
    public void revokeAllForUser(Long userId) {
        if (redis == null || userId == null) {
            return;
        }
        redis.opsForValue().set(USER_PREFIX + userId, String.valueOf(Instant.now().getEpochSecond()), accessTokenTtl);
    }

    @Override
    public boolean isRevoked(FkJwtClaims claims) {
        if (redis == null) {
            return false;
        }
        try {
            if (claims.jti() != null && Boolean.TRUE.equals(redis.hasKey(TOKEN_PREFIX + claims.jti()))) {
                return true;
            }
            String cutoff = redis.opsForValue().get(USER_PREFIX + claims.userId());
            return cutoff != null && claims.issuedAt() != null
                    && claims.issuedAt().getEpochSecond() <= Long.parseLong(cutoff);
        } catch (RuntimeException e) {
            log.error("Token revocation check failed (Redis unavailable?) — {}", failClosed ? "rejecting" : "allowing", e);
            return failClosed;
        }
    }
}
