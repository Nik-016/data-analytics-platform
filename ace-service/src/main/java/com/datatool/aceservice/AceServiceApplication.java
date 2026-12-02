package com.datatool.aceservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * ACE integration service entry point. Phase 1 skeleton: builds, registers
 * with Eureka, enforces JWT. Phase 4 adds SFTP retrieval + ACE integration.
 *
 * <p>"ACE" is the platform name as given by the project requirements; its full
 * expansion is not assumed here and will be confirmed during Phase 4.
 */
@SpringBootApplication(scanBasePackages = {"com.datatool.aceservice", "com.datatool.shared"})
@EnableDiscoveryClient
public class AceServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AceServiceApplication.class, args);
    }
}
