package com.datatool.auth.service;

import com.datatool.auth.domain.User;
import com.datatool.auth.security.JwtTokenSigner;
import com.datatool.shared.dto.LoginRequest;
import com.datatool.shared.dto.LoginResponse;
import com.datatool.shared.exception.UnauthorizedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Login flow: load the user, verify the password with BCrypt, issue a JWT.
 *
 * <p>The same error message is returned whether the username is unknown or the
 * password is wrong, so an attacker cannot enumerate valid usernames.
 */
@Service
public class AuthService {

    private final UserService userService;
    private final JwtTokenSigner tokenSigner;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserService userService, JwtTokenSigner tokenSigner, PasswordEncoder passwordEncoder) {
        this.userService = userService;
        this.tokenSigner = tokenSigner;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = userService.findByUsername(request.username())
                .orElseThrow(() -> new UnauthorizedException("Invalid username or password"));
        if (!user.isEnabled()) {
            throw new UnauthorizedException("Account is disabled");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid username or password");
        }
        String token = tokenSigner.issueAccessToken(user.getUsername(), user.getRoles());
        return LoginResponse.of(token, tokenSigner.getExpirationMs(),
                user.getUsername(), user.getRoles().stream().map(r -> r.name()).toList());
    }
}
