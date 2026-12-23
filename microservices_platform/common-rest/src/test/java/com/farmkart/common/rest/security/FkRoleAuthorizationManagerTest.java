package com.farmkart.common.rest.security;

import com.farmkart.starter.common.enums.UserRoleEnum;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The platform's RBAC decision point (ADR-0010): path → allowed roles via
 * {@code FkApiRoleRegistry}, master admin bypass, deny-by-default for
 * unauthenticated access to the API.
 */
class FkRoleAuthorizationManagerTest {

    private final FkRoleAuthorizationManager manager = new FkRoleAuthorizationManager();

    @Test
    void allowsPublicPathsWithoutAuthentication() {
        assertThat(decide(null, "/farm-kart/api/v1/auth/login")).isTrue();
    }

    @Test
    void deniesProtectedPathWithoutAuthentication() {
        assertThat(decide(null, "/farm-kart/api/v1/orders/42")).isFalse();
    }

    @Test
    void deniesAnonymousAuthenticationOnApiPaths() {
        Authentication anonymous = new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
        assertThat(decide(anonymous, "/farm-kart/api/v1/orders/42")).isFalse();
    }

    @Test
    void allowsRoleListedForThePath() {
        assertThat(decide(user(UserRoleEnum.CUSTOMER), "/farm-kart/api/v1/orders/42")).isTrue();
    }

    @Test
    void deniesRoleNotListedForThePath() {
        assertThat(decide(user(UserRoleEnum.CUSTOMER), "/farm-kart/api/v1/admin/users")).isFalse();
    }

    @Test
    void masterAdminBypassesEveryRule() {
        assertThat(decide(user(UserRoleEnum.MASTER_ADMIN), "/farm-kart/api/v1/admin/users")).isTrue();
        assertThat(decide(user(UserRoleEnum.MASTER_ADMIN), "/farm-kart/api/v1/orders/42")).isTrue();
    }

    @Test
    void unlistedApiPathRequiresAnyAuthenticatedRole() {
        assertThat(decide(user(UserRoleEnum.CUSTOMER), "/farm-kart/api/v1/brand-new-feature/x")).isTrue();
        assertThat(decide(null, "/farm-kart/api/v1/brand-new-feature/x")).isFalse();
    }

    @Test
    void guestsBrowseProductsButLogInToOrder() {
        // e-commerce storefront behavior: reading the catalog needs no login...
        assertThat(decide(null, "GET", "/farm-kart/api/v1/products")).isTrue();
        assertThat(decide(null, "GET", "/farm-kart/api/v1/catalog/categories")).isTrue();
        assertThat(decide(null, "GET", "/farm-kart/api/v1/framework/models/product/views")).isTrue();
        // ...but acting does: writes on browse paths and anything order-side
        assertThat(decide(null, "POST", "/farm-kart/api/v1/products")).isFalse();
        assertThat(decide(null, "GET", "/farm-kart/api/v1/orders")).isFalse();
        assertThat(decide(null, "POST", "/farm-kart/api/v1/orders")).isFalse();
    }

    private boolean decide(Authentication authentication, String uri) {
        return decide(authentication, "GET", uri);
    }

    private boolean decide(Authentication authentication, String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRequestURI(uri);
        RequestAuthorizationContext context = new RequestAuthorizationContext(request);
        return manager.check(() -> authentication, context).isGranted();
    }

    private Authentication user(UserRoleEnum role) {
        FkUserPrincipal principal = new FkUserPrincipal(7L, role);
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }
}
