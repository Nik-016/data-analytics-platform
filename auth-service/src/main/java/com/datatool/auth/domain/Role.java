package com.datatool.auth.domain;

/**
 * Application roles. Stored in the database as strings (never ordinals).
 * Granted authorities are derived as {@code ROLE_<name>} (e.g. ROLE_ADMIN).
 */
public enum Role {
    USER,
    ADMIN
}
