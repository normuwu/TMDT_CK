package com.tmdt.model;

/**
 * Mirrors the DB ENUM: role IN ('CUSTOMER','SELLER','ADMIN').
 * Note: the plan mentioned "SUPPLIER" but the real schema uses SELLER.
 */
public enum Role {
    CUSTOMER, SELLER, ADMIN;

    /**
     * Returns null when the value is not one of the three supported roles.
     * A legacy WAREHOUSE value therefore yields null: the account is NOT
     * silently converted to CUSTOMER, it simply cannot sign in until the
     * database migration in database/migration_remove_warehouse_role.sql
     * has been applied.
     */
    public static Role fromString(String value) {
        if (value == null) return null;
        try {
            return Role.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
