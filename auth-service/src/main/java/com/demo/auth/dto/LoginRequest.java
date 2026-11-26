package com.demo.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** Body for POST /api/auth/login. Bean Validation enforces non-blank fields. */
public record LoginRequest(
        @NotBlank(message = "username is required") String username,
        @NotBlank(message = "password is required") String password) {
}
