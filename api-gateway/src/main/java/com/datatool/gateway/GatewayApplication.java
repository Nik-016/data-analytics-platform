package com.datatool.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.actuate.autoconfigure.security.reactive.ReactiveManagementWebSecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.reactive.ReactiveSecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * API Gateway (reactive / WebFlux).
 *
 * <p>It does two things:
 *   1. Validates the JWT on every non-public route (see {@code GatewayJwtFilter}).
 *   2. Routes the request to the right microservice through Eureka (lb://).
 *
 * <p>Spring Security's servlet/reactive auto-configurations AND the actuator's
 * reactive management security are EXCLUDED because JWT enforcement is handled
 * by our own {@code GlobalFilter}. Excluding the main security configs alone
 * is not enough: the actuator management security would then try to build a
 * {@code ServerHttpSecurity} bean that no longer exists and fail to start, so
 * it must be excluded too. Downstream services still validate the JWT
 * independently.
 *
 * <p>We deliberately scan ONLY the gateway package. The shared library's
 * servlet-only components (JWT servlet filter, @RestControllerAdvice) must not
 * be registered in a reactive application.
 */
@SpringBootApplication(
        scanBasePackages = "com.datatool.gateway",
        exclude = {
                SecurityAutoConfiguration.class,
                ReactiveSecurityAutoConfiguration.class,
                ReactiveManagementWebSecurityAutoConfiguration.class
        })
@EnableDiscoveryClient
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
