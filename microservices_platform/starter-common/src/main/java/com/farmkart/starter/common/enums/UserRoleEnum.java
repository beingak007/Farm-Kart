package com.farmkart.starter.common.enums;

/**
 * Platform-wide user roles. {@link #MASTER_ADMIN} bypasses all API restrictions.
 */
public enum UserRoleEnum implements StringValuedEnum {

    MASTER_ADMIN("MASTER_ADMIN"),
    VENDOR("VENDOR"),
    DISTRIBUTOR("DISTRIBUTOR"),
    RESELLER("RESELLER"),
    BUYER("BUYER"),
    SELLER("SELLER"),
    CUSTOMER("CUSTOMER"),

    /** Grows produce and offers it to yards; the farm side of the marketplace. */
    FARMER("FARMER"),
    /** Runs a yard (mandi) that buys material from farmers and publishes buying prices. */
    YARD_OWNER("YARD_OWNER"),
    /** Owns or operates storage warehouses that farmers and yards book. */
    WAREHOUSE_OWNER("WAREHOUSE_OWNER"),

    /** @deprecated Use {@link #MASTER_ADMIN} */
    @Deprecated
    ADMIN("ADMIN");

    private final String value;

    UserRoleEnum(String value) {
        this.value = value;
    }

    @Override
    public String getValue() {
        return value;
    }

    public String authority() {
        return "ROLE_" + name();
    }

    public boolean isMasterAdmin() {
        return this == MASTER_ADMIN || this == ADMIN;
    }

    public static UserRoleEnum getFkUserRoleEnum(String value) {
        return StringValuedEnumSupport.fromValue(UserRoleEnum.class, value);
    }

    /** Resolves role from JWT/DB value; maps legacy ADMIN → MASTER_ADMIN privileges. */
    public static UserRoleEnum resolve(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        UserRoleEnum role = getFkUserRoleEnum(value.toUpperCase());
        if (role == null) {
            return null;
        }
        return role == ADMIN ? MASTER_ADMIN : role;
    }
}
