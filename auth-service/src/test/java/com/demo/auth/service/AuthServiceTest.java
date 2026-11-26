package com.demo.auth.service;

import com.demo.auth.dto.AuthResponse;
import com.demo.auth.dto.LoginRequest;
import com.demo.auth.dto.RegisterRequest;
import com.demo.auth.entity.User;
import com.demo.auth.exception.ApiException;
import com.demo.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure unit tests for AuthService with Mockito (no Spring context, no DB).
 * Covers the happy path and the duplicate-username rejection.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository repo;
    @Mock private PasswordEncoder encoder;
    @Mock private AuthenticationManager authManager;
    @Mock private JwtService jwtService;

    @InjectMocks private AuthService authService;

    @BeforeEach
    void stubJwt() {
        // every test issues a predictable token
        when(jwtService.generateToken(anyString(), any())).thenReturn("mock-jwt");
    }

    @Test
    void register_newUser_returnsTokenWithUserRole() {
        RegisterRequest req = new RegisterRequest("alice", "alice@demo.com", "secret1");
        when(repo.existsByUsername("alice")).thenReturn(false);
        when(repo.existsByEmail("alice@demo.com")).thenReturn(false);
        when(encoder.encode("secret1")).thenReturn("hashed");

        AuthResponse res = authService.register(req);

        assertEquals("mock-jwt", res.token());
        assertEquals("alice", res.username());
        assertEquals("alice@demo.com", res.email());
        assertEquals(List.of("USER"), res.roles());
        verify(repo, times(1)).save(any(User.class));
    }

    @Test
    void register_duplicateUsername_throws() {
        RegisterRequest req = new RegisterRequest("admin", "x@demo.com", "secret1");
        when(repo.existsByUsername("admin")).thenReturn(true);

        assertThrows(ApiException.class, () -> authService.register(req));
        verify(repo, never()).save(any(User.class));   // must not persist on conflict
    }

    @Test
    void login_validCredentials_returnsTokenWithUserRoles() {
        User stored = new User();
        stored.setUsername("bob");
        stored.setEmail("bob@demo.com");
        stored.setPassword("hashed");
        stored.setRoles("USER,ADMIN");

        when(repo.findByUsername("bob")).thenReturn(Optional.of(stored));

        AuthResponse res = authService.login(new LoginRequest("bob", "secret1"));

        assertEquals("mock-jwt", res.token());
        assertEquals(List.of("USER", "ADMIN"), res.roles());
        verify(authManager, times(1)).authenticate(any(UsernamePasswordAuthenticationToken.class));
    }
}
