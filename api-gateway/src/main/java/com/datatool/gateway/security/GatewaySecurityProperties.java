package com.datatool.gateway.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Paths the Gateway serves WITHOUT a JWT (login, register, health/info).
 * Configurable so you can open more endpoints without code changes.
 */
@ConfigurationProperties(prefix = "app.security")
public class GatewaySecurityProperties {

    private List<String> publicPaths = List.of(
            "/api/auth/login",
            "/api/auth/register",
            "/actuator/health",
            "/actuator/health/**",
            "/actuator/info");

    public List<String> getPublicPaths() { return publicPaths; }
    public void setPublicPaths(List<String> publicPaths) { this.publicPaths = publicPaths; }
}
