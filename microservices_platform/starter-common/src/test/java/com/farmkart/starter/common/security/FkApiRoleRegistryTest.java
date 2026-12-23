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

    @Test
    void browsePathsAreReadableWithoutLogin() {
        assertThat(FkApiRoleRegistry.isPublicRead("GET", "/api/v1/products")).isTrue();
        assertThat(FkApiRoleRegistry.isPublicRead("GET", "/api/v1/products/42")).isTrue();
        assertThat(FkApiRoleRegistry.isPublicRead("GET", "/api/v1/catalog/categories")).isTrue();
        assertThat(FkApiRoleRegistry.isPublicRead("GET", "/api/v1/market-prices/onion")).isTrue();
        assertThat(FkApiRoleRegistry.isPublicRead("GET", "/api/v1/framework/models/product/views/product_list/grid")).isTrue();
        assertThat(FkApiRoleRegistry.isPublicRead("GET", "/api/v1/warehouses/state/Maharashtra")).isTrue();
    }

    @Test
    void warehouseDetailsAreVisibleToBothFarmerAndYardRoles() {
        Optional<Set<UserRoleEnum>> roles = FkApiRoleRegistry.allowedRoles("/api/v1/warehouses/nearby");
        assertThat(roles).isPresent();
        // the owner, the farm side and the yard side all see warehouses
        assertThat(roles.get()).contains(
                UserRoleEnum.WAREHOUSE_OWNER, UserRoleEnum.FARMER, UserRoleEnum.YARD_OWNER,
                UserRoleEnum.SELLER, UserRoleEnum.VENDOR, UserRoleEnum.DISTRIBUTOR);
    }

    @Test
    void domainRolesWorkAlongsideTheirLegacyAliases() {
        // FARMER stands next to SELLER/VENDOR on the farm side
        assertThat(FkApiRoleRegistry.allowedRoles("/api/v1/farmers/me").orElseThrow())
                .contains(UserRoleEnum.FARMER, UserRoleEnum.SELLER, UserRoleEnum.VENDOR);
        // yard requests carry both sides: FARMER offers, YARD_OWNER decides
        assertThat(FkApiRoleRegistry.allowedRoles("/api/v1/yard-requests").orElseThrow())
                .contains(UserRoleEnum.FARMER, UserRoleEnum.YARD_OWNER);
        // YARD_OWNER publishes yard buying prices like DISTRIBUTOR used to
        assertThat(FkApiRoleRegistry.allowedRoles("/api/v1/market-prices/yard").orElseThrow())
                .contains(UserRoleEnum.YARD_OWNER, UserRoleEnum.DISTRIBUTOR);
        // pure buy-side paths stay closed to the new roles
        assertThat(FkApiRoleRegistry.allowedRoles("/api/v1/orders/1").orElseThrow())
                .doesNotContain(UserRoleEnum.FARMER, UserRoleEnum.YARD_OWNER, UserRoleEnum.WAREHOUSE_OWNER);
    }

    @Test
    void guestAccessStopsAtWritesAndActions() {
        // writes on browse paths still need a logged-in role
        assertThat(FkApiRoleRegistry.isPublicRead("POST", "/api/v1/products")).isFalse();
        assertThat(FkApiRoleRegistry.isPublicRead("DELETE", "/api/v1/products/42")).isFalse();
        // ordering is where login starts
        assertThat(FkApiRoleRegistry.isPublicRead("GET", "/api/v1/orders")).isFalse();
        assertThat(FkApiRoleRegistry.isPublicRead("POST", "/api/v1/orders")).isFalse();
        // warehouse details are browsable, booking is not
        assertThat(FkApiRoleRegistry.isPublicRead("POST", "/api/v1/warehouses/book")).isFalse();
        assertThat(FkApiRoleRegistry.isPublicRead("POST", "/api/v1/warehouses/smart-book")).isFalse();
    }
}
