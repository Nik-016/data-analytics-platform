package com.demo.auth.dto;

import java.util.List;

/**
 * Response for register and login (and /me, where token is null).
 *
 *   token    = signed JWT (null for /me since the caller already has one)
 *   username, email, roles = the authenticated user's profile
 */
public record AuthResponse(String token, String username, String email, List<String> roles) {
}
