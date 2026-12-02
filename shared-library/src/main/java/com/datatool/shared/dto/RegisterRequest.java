package com.datatool.shared.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Registration payload. {@code roles} is optional; the Auth Service assigns
 * the default {@code ROLE_USER} when the caller does not supply roles, and
 * only an administrator may assign elevated roles such as {@code ROLE_ADMIN}.
 */
public record RegisterRequest(
        @NotBlank @Size(min = 3, max = 64) String username,
        @NotBlank @Size(min = 6, max = 128) String password,
        @NotBlank @Email @Size(max = 128) String email,
        List<String> roles) {
}
