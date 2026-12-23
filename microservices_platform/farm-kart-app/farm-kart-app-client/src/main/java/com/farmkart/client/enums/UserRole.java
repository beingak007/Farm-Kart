package com.farmkart.client.enums;

import com.farmkart.starter.common.enums.UserRoleEnum;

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
