package com.farmkart.starter.common.security;

import java.time.Instant;

/**
 * Access-token revocation (logout, logout-all-devices, password reset).
 *
 * <p>JWTs are stateless, so revocation state lives in a shared store (Redis). Entries only need to
 * outlive the token itself, so they expire on their own.
 */
public interface FkTokenRevocationService {

    /** Rejects this one token until it would have expired anyway. */
    void revokeToken(String jti, Instant expiresAt);

    /** Rejects every access token of the user issued up to now. */
    void revokeAllForUser(Long userId);

    boolean isRevoked(FkJwtClaims claims);

    /** Used when Redis is not on the classpath (services that do not need revocation). */
    FkTokenRevocationService NOOP = new FkTokenRevocationService() {
        @Override
        public void revokeToken(String jti, Instant expiresAt) {
            // nothing to store
        }

        @Override
        public void revokeAllForUser(Long userId) {
            // nothing to store
        }

        @Override
        public boolean isRevoked(FkJwtClaims claims) {
            return false;
        }
    };
}
