package com.demo.auth.config;

import com.demo.auth.entity.User;
import com.demo.auth.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Seeds two demo users on startup (idempotent — only if they don't exist):
 *   admin / admin123  -> roles USER,ADMIN
 *   user  / user123   -> role USER
 *
 * Lets you log in and test role-based behavior immediately without manual setup.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository repo;
    private final PasswordEncoder encoder;

    public DataSeeder(UserRepository repo, PasswordEncoder encoder) {
        this.repo = repo;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        if (!repo.existsByUsername("admin")) {
            User admin = new User();
            admin.setUsername("admin");
            admin.setEmail("admin@demo.com");
            admin.setPassword(encoder.encode("admin123"));
            admin.setRoles("USER,ADMIN");
            repo.save(admin);
        }
        if (!repo.existsByUsername("user")) {
            User user = new User();
            user.setUsername("user");
            user.setEmail("user@demo.com");
            user.setPassword(encoder.encode("user123"));
            user.setRoles("USER");
            repo.save(user);
        }
    }
}
