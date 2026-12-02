package com.datatool.powerbiservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Power BI integration service entry point. Phase 1 skeleton: builds,
 * registers with Eureka, enforces JWT. Phase 4 adds SFTP retrieval + Power BI
 * REST API integration.
 */
@SpringBootApplication(scanBasePackages = {"com.datatool.powerbiservice", "com.datatool.shared"})
@EnableDiscoveryClient
public class PowerbiServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PowerbiServiceApplication.class, args);
    }
}
