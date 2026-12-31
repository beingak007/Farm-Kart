package com.farmkart.starter.common.security;

import com.farmkart.starter.common.enums.UserRoleEnum;
import io.jsonwebtoken.MalformedJwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FkJwtTokenServiceTest {

    private final FkJwtTokenService service = new FkJwtTokenService(
            "unit-test-secret-key-with-at-least-256-bits-of-entropy-000000", 15);

    @Test
    void roundTripsSignedToken() {
        String token = service.generateAccessToken(42L, UserRoleEnum.FARMER);

        FkJwtClaims claims = service.parse(token);

        assertThat(claims.userId()).isEqualTo(42L);
        assertThat(claims.role()).isEqualTo(UserRoleEnum.FARMER);
    }

    @Test
    void rejectsOversizedTokenBeforeParsing() {
        String oversized = "a".repeat(FkJwtTokenService.MAX_TOKEN_LENGTH + 1);

        assertThatThrownBy(() -> service.parse(oversized))
                .isInstanceOf(MalformedJwtException.class);
    }

    @Test
    void rejectsNullToken() {
        assertThatThrownBy(() -> service.parse(null))
                .isInstanceOf(MalformedJwtException.class);
    }
}
