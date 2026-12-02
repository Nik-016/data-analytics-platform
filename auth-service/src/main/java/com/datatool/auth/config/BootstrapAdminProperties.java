package com.datatool.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Default administrator created on first startup (only when no admin user
 * exists yet). Change these values through environment variables on first
 * deploy, then rotate the password from the UI/API.
 */
@ConfigurationProperties(prefix = "app.bootstrap.admin")
public class BootstrapAdminProperties {

    private String username = "admin";
    private String password = "change-me-now";
    private String email = "admin@datatool.local";

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
