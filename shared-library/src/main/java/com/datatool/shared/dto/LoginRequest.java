package com.datatool.shared.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Login payload. Both fields are required; password length mirrors the
 * registration rule so a mis-typed short password fails fast with a clear
 * validation error rather than a generic 401.
 */
public record LoginRequest(
        @NotBlank @Size(min = 3, max = 64) String username,
        @NotBlank @Size(min = 6, max = 128) String password) {
}
