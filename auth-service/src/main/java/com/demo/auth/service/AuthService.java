package com.demo.auth.service;

import com.demo.auth.dto.AuthResponse;
import com.demo.auth.dto.LoginRequest;
import com.demo.auth.dto.RegisterRequest;
import com.demo.auth.entity.User;
import com.demo.auth.exception.ApiException;
import com.demo.auth.repository.UserRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Business logic for register and login.
 *
 * register: validate uniqueness, BCrypt-hash the password, persist a USER,
 *           and immediately issue a JWT so the client is logged in.
 * login:    delegate credential check to Spring Security's AuthenticationManager
 *           (it uses CustomUserDetailsService + BCrypt), then issue a JWT.
 * current:  build a profile response for the caller identified by their JWT.
 */
@Service
public class AuthService {

    private final UserRepository repo;
    private final PasswordEncoder encoder;
    private final AuthenticationManager authManager;
    private final JwtService jwtService;

    public AuthService(UserRepository repo, PasswordEncoder encoder,
                       AuthenticationManager authManager, JwtService jwtService) {
        this.repo = repo;
        this.encoder = encoder;
        this.authManager = authManager;
        this.jwtService = jwtService;
    }

    public AuthResponse register(RegisterRequest req) {
        if (repo.existsByUsername(req.username())) {
            throw new ApiException("Username already taken");
        }
        if (repo.existsByEmail(req.email())) {
            throw new ApiException("Email already registered");
        }
        User user = new User();
        user.setUsername(req.username());
        user.setEmail(req.email());
        user.setPassword(encoder.encode(req.password()));
        user.setRoles("USER");                       // new users are plain USERs
        repo.save(user);

        List<String> roles = user.roleList();
        String token = jwtService.generateToken(user.getUsername(), roles);
        return new AuthResponse(token, user.getUsername(), user.getEmail(), roles);
    }

    public AuthResponse login(LoginRequest req) {
        // Throws BadCredentialsException (-> 401 via GlobalExceptionHandler) on mismatch.
        authManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.username(), req.password()));
        User user = repo.findByUsername(req.username())
                .orElseThrow(() -> new ApiException("User not found"));
        List<String> roles = user.roleList();
        String token = jwtService.generateToken(user.getUsername(), roles);
        return new AuthResponse(token, user.getUsername(), user.getEmail(), roles);
    }

    /** Used by GET /api/auth/me: the caller is already authenticated via JWT. */
    public AuthResponse current(UserDetails principal) {
        User user = repo.findByUsername(principal.getUsername())
                .orElseThrow(() -> new ApiException("User not found"));
        List<String> roles = user.roleList();
        return new AuthResponse(null, user.getUsername(), user.getEmail(), roles);
    }
}
