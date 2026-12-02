package com.datatool.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Auth Service entry point.
 *
 * <p>{@code scanBasePackages} includes both the service package and the shared
 * library package so that the shared JWT filter, token provider, exception
 * handler and JSON error handlers are registered as beans here too.
 */
@SpringBootApplication(scanBasePackages = {"com.datatool.auth", "com.datatool.shared"})
@EnableDiscoveryClient
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
