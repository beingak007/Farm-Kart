package com.farmkart.starter.common.security;

import com.farmkart.starter.common.enums.UserRoleEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class RedisTokenRevocationServiceTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
    }

    private RedisTokenRevocationService service(boolean failClosed) {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        return new RedisTokenRevocationService(provider, 15, failClosed);
    }

    private static FkJwtClaims claims(Instant iat) {
        return new FkJwtClaims(7L, UserRoleEnum.CUSTOMER, "jti-1", iat, iat.plusSeconds(900));
    }

    @Test
    void revokedJtiIsRejected() {
        when(redis.hasKey("jwt:revoked:jti-1")).thenReturn(true);
        assertTrue(service(false).isRevoked(claims(Instant.now())));
    }

    @Test
    void cleanTokenIsAccepted() {
        assertFalse(service(false).isRevoked(claims(Instant.now())));
    }

    @Test
    void tokenIssuedBeforeUserCutoffIsRejected() {
        Instant iat = Instant.now().minusSeconds(60);
        when(ops.get("jwt:revoked-after:7")).thenReturn(String.valueOf(Instant.now().getEpochSecond()));
        assertTrue(service(false).isRevoked(claims(iat)));
    }

    @Test
    void tokenIssuedAfterUserCutoffIsAccepted() {
        Instant iat = Instant.now();
        when(ops.get("jwt:revoked-after:7")).thenReturn(String.valueOf(iat.getEpochSecond() - 30));
        assertFalse(service(false).isRevoked(claims(iat)));
    }

    @Test
    void revokeTokenStoresEntryWithRemainingLifetimeAsTtl() {
        service(false).revokeToken("jti-1", Instant.now().plusSeconds(600));
        verify(ops).set(eq("jwt:revoked:jti-1"), eq("1"), argThat((Duration d) -> d.getSeconds() > 590 && d.getSeconds() <= 600));
    }

    @Test
    void expiredTokenIsNotStored() {
        service(false).revokeToken("jti-1", Instant.now().minusSeconds(5));
        verify(ops, never()).set(any(), any(), any(Duration.class));
    }

    @Test
    void redisOutageFailsOpenByDefault() {
        when(redis.hasKey(anyString())).thenThrow(new IllegalStateException("down"));
        assertFalse(service(false).isRevoked(claims(Instant.now())));
    }

    @Test
    void redisOutageCanFailClosed() {
        when(redis.hasKey(anyString())).thenThrow(new IllegalStateException("down"));
        assertTrue(service(true).isRevoked(claims(Instant.now())));
    }
}
