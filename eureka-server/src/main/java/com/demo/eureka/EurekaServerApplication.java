package com.demo.eureka;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/**
 * Eureka Server — the service registry.
 *
 * Every other service registers here on startup and looks up the
 * addresses of the services it needs to call. This is what lets the
 * api-gateway route "lb://data-service" without hard-coding a host.
 *
 * Run this first; everything else depends on it being up on :8761.
 */
@SpringBootApplication
@EnableEurekaServer
public class EurekaServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(EurekaServerApplication.class, args);
    }
}
