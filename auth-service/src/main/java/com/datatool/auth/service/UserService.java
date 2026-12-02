package com.datatool.auth.service;

import com.datatool.auth.domain.Role;
import com.datatool.auth.domain.User;
import com.datatool.auth.repository.UserRepository;
import com.datatool.shared.dto.AuthUserResponse;
import com.datatool.shared.dto.RegisterRequest;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.shared.exception.ConflictException;
import com.datatool.shared.security.SecurityConstants;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * User account operations. All write methods are transactional. Passwords are
 * hashed before persistence; raw passwords are never stored or logged.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AuthUserResponse register(RegisterRequest request, boolean callerIsAdmin) {
        if (userRepository.existsByUsername(request.username())) {
            throw new ConflictException("Username already exists: " + request.username());
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new ConflictException("Email already registered: " + request.email());
        }
        Set<Role> roles = resolveRoles(request.roles(), callerIsAdmin);
        String hash = passwordEncoder.encode(request.password());
        User saved = userRepository.save(new User(request.username(), request.email(), hash, roles));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    @Transactional(readOnly = true)
    public List<AuthUserResponse> findAll() {
        return userRepository.findAll().stream().map(this::toResponse).toList();
    }

    /**
     * Map a persisted {@link User} to the public {@link AuthUserResponse} DTO.
     * The password hash is deliberately not included.
     */
    public AuthUserResponse toResponse(User user) {
        List<String> roles = user.getRoles().stream().map(Role::name).toList();
        return new AuthUserResponse(user.getId(), user.getUsername(), user.getEmail(), roles, user.isEnabled());
    }

    private Set<Role> resolveRoles(List<String> requested, boolean callerIsAdmin) {
        if (requested == null || requested.isEmpty()) {
            return Set.of(Role.USER);
        }
        Set<Role> roles = new HashSet<>();
        for (String raw : requested) {
            Role role = parseRole(raw);
            if (role == Role.ADMIN && !callerIsAdmin) {
                throw new AccessDeniedException("Only an administrator may assign the ADMIN role");
            }
            roles.add(role);
        }
        if (roles.isEmpty()) {
            roles.add(Role.USER);
        }
        return roles;
    }

    private Role parseRole(String raw) {
        try {
            return Role.valueOf(raw.trim().toUpperCase().replace("ROLE_", ""));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unknown role: " + raw);
        }
    }

    /** True when the current authentication carries the ADMIN authority. */
    public static boolean isAdmin(org.springframework.security.core.Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(SecurityConstants.ROLE_ADMIN));
    }

    /** Convenience for tests/bootstrapping. */
    @Transactional
    public User createIfAbsent(String username, String email, String rawPassword, Set<Role> roles) {
        return userRepository.findByUsername(username).orElseGet(() -> {
            String hash = passwordEncoder.encode(rawPassword);
            return userRepository.save(new User(username, email, hash, roles));
        });
    }
}
