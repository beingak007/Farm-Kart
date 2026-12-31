package com.farmkart.client.enums;

import com.farmkart.starter.common.enums.UserRoleEnum;

import java.util.Set;

/**
 * Farm Kart App user roles — aligned with {@link UserRoleEnum} platform registry.
 */
public enum UserRole {
    MASTER_ADMIN,
    VENDOR,
    DISTRIBUTOR,
    RESELLER,
    BUYER,
    SELLER,
    CUSTOMER,

    /** Grows produce and offers it to yards; the farm side of the marketplace. */
    FARMER,
    /** Runs a yard (mandi) that buys material from farmers and publishes buying prices. */
    YARD_OWNER,
    /** Owns or operates storage warehouses that farmers and yards book. */
    WAREHOUSE_OWNER,

    /** @deprecated Use {@link #MASTER_ADMIN} */
    @Deprecated
    ADMIN;

    /** Roles a person may pick for themself when joining — register form, Google or mobile OTP. */
    private static final Set<UserRole> SELF_SIGNUP = Set.of(BUYER, FARMER, YARD_OWNER, WAREHOUSE_OWNER);

    /**
     * The role a brand-new signup actually gets: the requested one when it is
     * self-servable, otherwise BUYER. Admin and internal roles can never be
     * requested from outside, whatever the request claims.
     */
    public static UserRole forSignup(UserRole requested) {
        return requested != null && SELF_SIGNUP.contains(requested) ? requested : BUYER;
    }

    public UserRoleEnum toFkRole() {
        return switch (this) {
            case MASTER_ADMIN, ADMIN -> UserRoleEnum.MASTER_ADMIN;
            default -> UserRoleEnum.valueOf(name());
        };
    }

    public static UserRole fromFkRole(UserRoleEnum role) {
        if (role == null) {
            return CUSTOMER;
        }
        return switch (role) {
            case MASTER_ADMIN -> MASTER_ADMIN;
            case ADMIN -> MASTER_ADMIN;
            default -> UserRole.valueOf(role.name());
        };
    }
}
