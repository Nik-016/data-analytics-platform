package com.datatool.auth.bootstrap;

import com.datatool.auth.config.BootstrapAdminProperties;
import com.datatool.auth.domain.Role;
import com.datatool.auth.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Creates a default administrator on first startup so you can log in
 * immediately. Runs only when no user with the configured username exists.
 *
 * <p>The password is taken from configuration and hashed before storage; it is
 * never logged. Rotate it after first login.
 */
@Component
public class DefaultAdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DefaultAdminBootstrap.class);

    private final UserService userService;
    private final BootstrapAdminProperties properties;

    public DefaultAdminBootstrap(UserService userService, BootstrapAdminProperties properties) {
        this.userService = userService;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userService.findByUsername(properties.getUsername()).isPresent()) {
            log.info("Bootstrap admin '{}' already present - skipping creation.", properties.getUsername());
            return;
        }
        userService.createIfAbsent(
                properties.getUsername(),
                properties.getEmail(),
                properties.getPassword(),
                Set.of(Role.ADMIN, Role.USER));
        log.warn("Bootstrap admin '{}' created. CHANGE THE PASSWORD IMMEDIATELY.", properties.getUsername());
    }
}
