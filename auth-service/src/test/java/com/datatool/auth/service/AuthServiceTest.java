package com.datatool.auth.service;

import com.datatool.auth.domain.Role;
import com.datatool.auth.domain.User;
import com.datatool.auth.security.JwtTokenSigner;
import com.datatool.shared.dto.LoginRequest;
import com.datatool.shared.dto.LoginResponse;
import com.datatool.shared.exception.UnauthorizedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * Unit tests for {@link AuthService}. All collaborators are mocked so no Spring
 * context or database is needed. The same error is returned for an unknown
 * username and a wrong password (anti-enumeration).
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserService userService;
    @Mock private JwtTokenSigner tokenSigner;
    @Mock private PasswordEncoder passwordEncoder;

    @InjectMocks private AuthService authService;

    private User alice;

    @BeforeEach
    void setUp() {
        alice = new User("alice", "alice@datatool.local", "hashed", Set.of(Role.USER));
    }

    @Test
    void loginSucceedsWithCorrectPassword() {
        given(userService.findByUsername("alice")).willReturn(Optional.of(alice));
        given(passwordEncoder.matches("secret", "hashed")).willReturn(true);
        given(tokenSigner.getExpirationMs()).willReturn(3600_000L);
        given(tokenSigner.issueAccessToken("alice", alice.getRoles())).willReturn("jwt-token");

        LoginResponse response = authService.login(new LoginRequest("alice", "secret"));

        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.username()).isEqualTo("alice");
        assertThat(response.roles()).containsExactly("USER");
        assertThat(response.expiresIn()).isEqualTo(3600);
    }

    @Test
    void loginFailsWithWrongPassword() {
        given(userService.findByUsername("alice")).willReturn(Optional.of(alice));
        given(passwordEncoder.matches("wrong", "hashed")).willReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice", "wrong")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void loginFailsForUnknownUser() {
        given(userService.findByUsername("ghost")).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("ghost", "whatever")))
                .isInstanceOf(UnauthorizedException.class);
    }
}
