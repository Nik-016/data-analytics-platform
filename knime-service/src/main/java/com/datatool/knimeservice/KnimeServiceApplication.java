package com.datatool.knimeservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * KNIME integration service entry point. Phase 1 skeleton: builds, registers
 * with Eureka, enforces JWT. Phase 4 adds SFTP retrieval + KNIME execution.
 */
@SpringBootApplication(scanBasePackages = {"com.datatool.knimeservice", "com.datatool.shared"})
@EnableDiscoveryClient
public class KnimeServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(KnimeServiceApplication.class, args);
    }
}
