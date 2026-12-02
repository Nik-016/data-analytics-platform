package com.datatool.eureka;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/**
 * Eureka Server - the service registry.
 *
 * <p>Every other service registers itself here on startup and asks Eureka for
 * the addresses of the services it needs to call. Eureka itself does NOT
 * register with itself (it would be pointless) and does NOT fetch a registry.
 */
@SpringBootApplication
@EnableEurekaServer
public class EurekaServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(EurekaServerApplication.class, args);
    }
}
