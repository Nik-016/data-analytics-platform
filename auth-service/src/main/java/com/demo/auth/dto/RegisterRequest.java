package com.demo.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for POST /api/auth/register. Bean Validation enforces the rules. */
public record RegisterRequest(
        @NotBlank(message = "username is required")
        @Size(min = 3, max = 20, message = "username must be 3-20 characters")
        String username,

        @NotBlank(message = "email is required")
        @Email(message = "email must be valid")
        String email,

        @NotBlank(message = "password is required")
        @Size(min = 6, max = 50, message = "password must be at least 6 characters")
        String password) {
}
