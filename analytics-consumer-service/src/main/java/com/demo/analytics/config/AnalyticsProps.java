package com.demo.analytics.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Consumer tuning:
 *   pollIntervalMs   -> how often the poller wakes up
 *   dataServiceName  -> the Eureka service name to call back (lb-resolved)
 */
@ConfigurationProperties(prefix = "analytics")
public record AnalyticsProps(long pollIntervalMs, String dataServiceName) {
}
