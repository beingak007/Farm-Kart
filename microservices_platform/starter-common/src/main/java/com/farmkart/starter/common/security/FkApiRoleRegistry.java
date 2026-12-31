package com.farmkart.starter.common.security;

import com.farmkart.starter.common.enums.UserRoleEnum;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Maps normalized {@code /api/v1/...} paths to allowed roles.
 * {@link UserRoleEnum#MASTER_ADMIN} is handled separately (always allowed).
 */
public final class FkApiRoleRegistry {

    private record Rule(Pattern pattern, Set<UserRoleEnum> roles) {}

    private static final List<Rule> RULES = List.of(
            // The seller profile is the farm side of the marketplace.
            rule("/api/v1/sellers/", UserRoleEnum.FARMER),
            rule("/api/v1/buyers/", UserRoleEnum.BUYER),
            rule("/api/v1/farmers/", UserRoleEnum.FARMER),
            // Farmer offers (FARMER side) + yard decisions (YARD_OWNER side); the
            // controller's @PreAuthorize splits the two sides per endpoint.
            rule("/api/v1/yard-requests", UserRoleEnum.FARMER, UserRoleEnum.YARD_OWNER),
            rule("/api/v1/orders/", UserRoleEnum.BUYER),
            rule("/api/v1/products/", UserRoleEnum.FARMER, UserRoleEnum.BUYER),
            rule("/api/v1/payments/", UserRoleEnum.BUYER),
            rule("/api/v1/shipments/", UserRoleEnum.YARD_OWNER),
            // Warehouse details are visible to the warehouse owner AND both
            // marketplace sides: farmers planning deliveries, yards receiving them.
            rule("/api/v1/warehouses/", UserRoleEnum.WAREHOUSE_OWNER, UserRoleEnum.FARMER, UserRoleEnum.YARD_OWNER),
            rule("/api/v1/catalog/", UserRoleEnum.FARMER, UserRoleEnum.BUYER),
            rule("/api/v1/market-prices/", UserRoleEnum.FARMER, UserRoleEnum.YARD_OWNER, UserRoleEnum.BUYER),
            rule("/api/v1/notifications/", UserRoleEnum.FARMER, UserRoleEnum.YARD_OWNER, UserRoleEnum.WAREHOUSE_OWNER,
                    UserRoleEnum.BUYER),
            rule("/api/v1/admin/", UserRoleEnum.MASTER_ADMIN),
            rule("/api/v1/reports/", UserRoleEnum.MASTER_ADMIN),
            rule("/api/v1/ai-advisory/", UserRoleEnum.FARMER, UserRoleEnum.BUYER),
            rule("/api/v1/agent/", UserRoleEnum.FARMER, UserRoleEnum.YARD_OWNER, UserRoleEnum.WAREHOUSE_OWNER,
                    UserRoleEnum.BUYER),
            rule("/api/v1/framework/", UserRoleEnum.MASTER_ADMIN),
            rule("/api/v1/sheets/", UserRoleEnum.FARMER)
    );

    private static final Set<String> PUBLIC_PREFIXES = Set.of(
            "/api/v1/auth/",
            "/api/v1/currencies"
    );

    /**
     * Guest browsing (e-commerce style): these are readable WITHOUT login —
     * anyone can browse products, the catalog, mandi prices, and the view
     * metadata the UI needs to render them. Login starts where action starts:
     * orders, payments, carts and every write stay role-protected.
     */
    private static final Set<String> PUBLIC_READ_PREFIXES = Set.of(
            "/api/v1/products",
            "/api/v1/catalog",
            "/api/v1/market-prices",
            // government open-data mandi prices + their reference data (FARM-031):
            // browsable by anyone, written only by ingestion (admin-gated)
            "/api/v1/mandi-prices",
            "/api/v1/states",
            "/api/v1/districts",
            "/api/v1/markets",
            "/api/v1/commodities",
            "/api/v1/framework",
            // warehouse details are browsable like store locations; booking stays a write
            "/api/v1/warehouses"
    );

    private FkApiRoleRegistry() {}

    public static boolean isPublicPath(String normalizedPath) {
        if (normalizedPath == null) {
            return false;
        }
        return PUBLIC_PREFIXES.stream().anyMatch(normalizedPath::startsWith);
    }

    /** True when this request may be served to an anonymous user: a safe read on a browse path. */
    public static boolean isPublicRead(String httpMethod, String normalizedPath) {
        if (httpMethod == null || normalizedPath == null) {
            return false;
        }
        boolean safeMethod = "GET".equalsIgnoreCase(httpMethod) || "HEAD".equalsIgnoreCase(httpMethod);
        return safeMethod && PUBLIC_READ_PREFIXES.stream().anyMatch(normalizedPath::startsWith);
    }

    public static Optional<Set<UserRoleEnum>> allowedRoles(String normalizedPath) {
        if (normalizedPath == null || isPublicPath(normalizedPath)) {
            return Optional.empty();
        }
        for (Rule rule : RULES) {
            if (rule.pattern.matcher(normalizedPath).find()) {
                return Optional.of(rule.roles);
            }
        }
        // Authenticated API with no explicit rule — any logged-in role
        if (normalizedPath.startsWith("/api/v1/")) {
            return Optional.of(EnumSet.allOf(UserRoleEnum.class));
        }
        return Optional.empty();
    }

    public static String normalizePath(String requestUri) {
        if (requestUri == null) {
            return "";
        }
        int idx = requestUri.indexOf("/api/v1");
        return idx >= 0 ? requestUri.substring(idx) : requestUri;
    }

    private static Rule rule(String prefix, UserRoleEnum... roles) {
        String regex = Pattern.quote(prefix);
        return new Rule(Pattern.compile(regex), EnumSet.copyOf(Arrays.asList(roles)));
    }
}
