package com.datatool.tableauservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Tableau integration service entry point. Phase 1 skeleton: builds, registers
 * with Eureka, enforces JWT. Phase 4 adds SFTP retrieval + Tableau integration.
 */
@SpringBootApplication(scanBasePackages = {"com.datatool.tableauservice", "com.datatool.shared"})
@EnableDiscoveryClient
public class TableauServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(TableauServiceApplication.class, args);
    }
}
