package com.farmkart.starter.common.enums;

/**
 * Platform-wide user roles. {@link #MASTER_ADMIN} bypasses all API restrictions.
 */
public enum UserRoleEnum implements StringValuedEnum {

    MASTER_ADMIN("MASTER_ADMIN"),
    BUYER("BUYER"),

    /** Grows produce and offers it to yards; the farm side of the marketplace. */
    FARMER("FARMER"),
    /** Runs a yard (mandi) that buys material from farmers and publishes buying prices. */
    YARD_OWNER("YARD_OWNER"),
    /** Owns or operates storage warehouses that farmers and yards book. */
    WAREHOUSE_OWNER("WAREHOUSE_OWNER");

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
        return this == MASTER_ADMIN;
    }

    public static UserRoleEnum getFkUserRoleEnum(String value) {
        return StringValuedEnumSupport.fromValue(UserRoleEnum.class, value);
    }

    /**
     * Resolves a role from a JWT/DB value. Retired alias values from old
     * tokens and rows (FARM-034) resolve to their domain role: the farm side
     * to FARMER, the yard side to YARD_OWNER, shoppers to BUYER and legacy
     * ADMIN to MASTER_ADMIN.
     */
    public static UserRoleEnum resolve(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return switch (value.toUpperCase()) {
            case "ADMIN" -> MASTER_ADMIN;
            case "VENDOR", "SELLER", "RESELLER" -> FARMER;
            case "DISTRIBUTOR" -> YARD_OWNER;
            case "CUSTOMER" -> BUYER;
            default -> getFkUserRoleEnum(value.toUpperCase());
        };
    }
}
