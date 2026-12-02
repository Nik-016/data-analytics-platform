package com.datatool.shared.security;

/**
 * Role names and HTTP header constants shared across services. Centralising
 * them prevents string drift (e.g. one service writing "ADMIN" and another
 * "ROLE_ADMIN").
 */
public final class SecurityConstants {

    public static final String ROLE_USER = "ROLE_USER";
    public static final String ROLE_ADMIN = "ROLE_ADMIN";

    public static final String AUTHORIZATION_HEADER = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";

    /** Header the Gateway sets after it has validated the token (informational;
     * downstream services still validate the JWT themselves and must NOT trust
     * this header for authorization decisions). */
    public static final String X_USER_NAME = "X-User-Name";

    private SecurityConstants() { /* no instances */ }
}
