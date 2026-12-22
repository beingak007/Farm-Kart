package com.farmkart.starter.common.security;

import com.farmkart.starter.common.enums.UserRoleEnum;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FkApiRoleRegistryTest {

    @Test
    void normalizeStripsTheServletContextPrefix() {
        assertThat(FkApiRoleRegistry.normalizePath("/farm-kart/api/v1/orders/1"))
                .isEqualTo("/api/v1/orders/1");
        assertThat(FkApiRoleRegistry.normalizePath("/api/v1/orders/1"))
                .isEqualTo("/api/v1/orders/1");
    }

    @Test
    void authAndCurrencyEndpointsArePublic() {
        assertThat(FkApiRoleRegistry.isPublicPath("/api/v1/auth/login")).isTrue();
        assertThat(FkApiRoleRegistry.isPublicPath("/api/v1/currencies")).isTrue();
        assertThat(FkApiRoleRegistry.isPublicPath("/api/v1/orders/1")).isFalse();
    }

    @Test
    void adminPathsAllowOnlyMasterAdmin() {
        Optional<Set<UserRoleEnum>> roles = FkApiRoleRegistry.allowedRoles("/api/v1/admin/users");
        assertThat(roles).contains(Set.of(UserRoleEnum.MASTER_ADMIN));
    }

    @Test
    void orderPathsExcludeSellSideOnlyRoles() {
        Optional<Set<UserRoleEnum>> roles = FkApiRoleRegistry.allowedRoles("/api/v1/orders/1");
        assertThat(roles).isPresent();
        assertThat(roles.get()).contains(UserRoleEnum.BUYER, UserRoleEnum.CUSTOMER);
        assertThat(roles.get()).doesNotContain(UserRoleEnum.SELLER, UserRoleEnum.DISTRIBUTOR);
    }

    @Test
    void unlistedApiPathFallsBackToAnyAuthenticatedRole() {
        assertThat(FkApiRoleRegistry.allowedRoles("/api/v1/brand-new-feature/x"))
                .contains(EnumSet.allOf(UserRoleEnum.class));
    }

    @Test
    void nonApiPathsHaveNoRuleAndPublicPathsNone() {
        assertThat(FkApiRoleRegistry.allowedRoles("/error")).isEmpty();
        assertThat(FkApiRoleRegistry.allowedRoles("/api/v1/auth/login")).isEmpty();
    }
}
