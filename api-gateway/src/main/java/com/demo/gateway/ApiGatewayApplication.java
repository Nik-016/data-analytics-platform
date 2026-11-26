package com.demo.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * api-gateway entry point.
 *
 * The gateway is the single public entry point (port 8080). It:
 *   - routes /api/auth/** -> auth-service (via Eureka lb://)
 *   - routes /api/data/** -> data-service
 *   - validates the JWT on every non-public request (JwtAuthFilter)
 *   - forwards the caller's identity as X-User-Name / X-User-Roles headers
 *   - enables CORS for the React dev server
 *
 * Routes and CORS come from application.yml; the filter is a GlobalFilter.
 */
@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
