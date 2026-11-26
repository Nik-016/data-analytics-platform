package com.demo.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * auth-service entry point.
 *
 * Responsibilities:
 *   - POST /api/auth/register : create a user (BCrypt-hashed password, role USER)
 *   - POST /api/auth/login    : verify credentials, return a signed JWT
 *   - GET  /api/auth/me        : return the current user from a validated JWT
 *
 * Registers itself with Eureka so api-gateway can route /api/auth/** here.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AuthApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthApplication.class, args);
    }
}
