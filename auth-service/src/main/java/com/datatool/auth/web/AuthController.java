package com.datatool.auth.web;

import com.datatool.auth.domain.User;
import com.datatool.auth.service.AuthService;
import com.datatool.auth.service.UserService;
import com.datatool.shared.dto.AuthUserResponse;
import com.datatool.shared.dto.LoginRequest;
import com.datatool.shared.dto.LoginResponse;
import com.datatool.shared.dto.RegisterRequest;
import com.datatool.shared.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Auth Service REST endpoints. The Gateway routes {@code /api/auth/**} here.
 *
 * <p>Public: POST /api/auth/login, POST /api/auth/register (configured in
 * SecurityConfig). Everything else requires a valid JWT; GET /api/auth/users
 * additionally requires ROLE_ADMIN.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UserService userService;

    public AuthController(AuthService authService, UserService userService) {
        this.authService = authService;
        this.userService = userService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/register")
    public ResponseEntity<AuthUserResponse> register(@Valid @RequestBody RegisterRequest request) {
        boolean callerIsAdmin = UserService.isAdmin(SecurityContextHolder.getContext().getAuthentication());
        AuthUserResponse created = userService.register(request, callerIsAdmin);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /** Returns the currently authenticated user (proves the JWT is valid). */
    @GetMapping("/me")
    public AuthUserResponse me(Authentication authentication) {
        User user = userService.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("Current user not found"));
        return userService.toResponse(user);
    }

    /** Lightweight token-validity check the Gateway/frontend can call. */
    @GetMapping("/validate")
    public ResponseEntity<Map<String, Boolean>> validate(Authentication authentication) {
        return ResponseEntity.ok(Map.of("valid", true, "authenticated", authentication != null));
    }

    /** Admin-only: list all users. Demonstrates role-based authorization. */
    @GetMapping("/users")
    public List<AuthUserResponse> listUsers() {
        return userService.findAll();
    }
}
