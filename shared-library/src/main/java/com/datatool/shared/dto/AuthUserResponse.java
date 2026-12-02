package com.datatool.shared.dto;

import java.util.List;

/**
 * Public representation of a user account. Never includes the password hash.
 */
public record AuthUserResponse(Long id, String username, String email, List<String> roles, boolean enabled) {
}
