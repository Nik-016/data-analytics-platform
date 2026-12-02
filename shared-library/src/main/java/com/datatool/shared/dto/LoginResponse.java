package com.datatool.shared.dto;

import java.util.List;

/**
 * Successful login response. {@code accessToken} is the JWT the frontend must
 * send back as {@code Authorization: Bearer <accessToken>}. {@code expiresIn}
 * is expressed in seconds for convenience on the frontend.
 */
public record LoginResponse(
        String tokenType,
        String accessToken,
        long expiresIn,
        String username,
        List<String> roles) {

    public static final String TOKEN_TYPE = "Bearer";

    public static LoginResponse of(String accessToken, long expiresInMillis,
                                   String username, List<String> roles) {
        return new LoginResponse(TOKEN_TYPE, accessToken, expiresInMillis / 1000, username, roles);
    }
}
