package com.datatool.dataservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Data Service entry point. Owns CSV upload, processing and PostgreSQL storage
 * (implemented in Phase 2). Phase 1 ships only the protected status endpoint and
 * a working PostgreSQL/Flyway connection so connectivity is proven.
 */
@SpringBootApplication(scanBasePackages = {"com.datatool.dataservice", "com.datatool.shared"})
@EnableDiscoveryClient
public class DataServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataServiceApplication.class, args);
    }
}
