package com.datatool.analyticsconsumer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Analytics Consumer entry point. Phase 1 ships only the protected status
 * endpoint and a working PostgreSQL/Flyway connection. Phase 3 adds the job
 * model, asynchronous dispatch and status tracking.
 */
@SpringBootApplication(scanBasePackages = {"com.datatool.analyticsconsumer", "com.datatool.shared"})
@EnableDiscoveryClient
public class AnalyticsConsumerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AnalyticsConsumerApplication.class, args);
    }
}
