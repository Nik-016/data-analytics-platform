package com.datatool.auth.service;

import com.datatool.auth.domain.Role;
import com.datatool.auth.domain.User;
import com.datatool.auth.repository.UserRepository;
import com.datatool.shared.dto.AuthUserResponse;
import com.datatool.shared.dto.RegisterRequest;
import com.datatool.shared.exception.ConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for {@link UserService}. Verifies duplicate handling, role
 * resolution and that passwords are hashed before persistence.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @InjectMocks private UserService userService;

    @Test
    void registerAssignsUserRoleByDefaultAndHashesPassword() {
        given(userRepository.existsByUsername("alice")).willReturn(false);
        given(userRepository.existsByEmail("alice@x.com")).willReturn(false);
        given(passwordEncoder.encode("secret")).willReturn("encoded-hash");
        given(userRepository.save(any(User.class))).willAnswer(inv -> inv.getArgument(0));

        AuthUserResponse response = userService.register(
                new RegisterRequest("alice", "secret", "alice@x.com", null), false);

        assertThat(response.username()).isEqualTo("alice");
        assertThat(response.roles()).containsExactly("USER");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getPasswordHash()).isEqualTo("encoded-hash");
        assertThat(saved.getRoles()).containsExactly(Role.USER);
    }

    @Test
    void registerRejectsDuplicateUsername() {
        given(userRepository.existsByUsername("alice")).willReturn(true);

        assertThatThrownBy(() -> userService.register(
                new RegisterRequest("alice", "secret", "alice@x.com", null), false))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void registerRejectsDuplicateEmail() {
        given(userRepository.existsByUsername("alice")).willReturn(false);
        given(userRepository.existsByEmail("alice@x.com")).willReturn(true);

        assertThatThrownBy(() -> userService.register(
                new RegisterRequest("alice", "secret", "alice@x.com", null), false))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void nonAdminCannotAssignAdminRole() {
        assertThatThrownBy(() -> userService.register(
                new RegisterRequest("mallory", "secret", "m@x.com", List.of("ADMIN")), false))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void adminCanAssignAdminRole() {
        given(userRepository.existsByUsername("root")).willReturn(false);
        given(userRepository.existsByEmail("root@x.com")).willReturn(false);
        given(passwordEncoder.encode("secret")).willReturn("encoded-hash");
        given(userRepository.save(any(User.class))).willAnswer(inv -> inv.getArgument(0));

        AuthUserResponse response = userService.register(
                new RegisterRequest("root", "secret", "root@x.com", List.of("ADMIN")), true);

        assertThat(response.roles()).containsExactly("ADMIN");
    }
}
