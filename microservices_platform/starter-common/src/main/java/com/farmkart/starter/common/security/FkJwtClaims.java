package com.farmkart.starter.common.security;

import com.farmkart.starter.common.enums.UserRoleEnum;

import java.time.Instant;

/**
 * Verified contents of an access token.
 *
 * @param jti       unique token id, used for single-token revocation
 * @param issuedAt  token issue time (second precision), used for "revoke all before" checks
 * @param expiresAt token expiry, used to size the revocation entry TTL
 */
public record FkJwtClaims(Long userId, UserRoleEnum role, String jti, Instant issuedAt, Instant expiresAt) {}
