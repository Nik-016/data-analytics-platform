package com.datatool.analyticsconsumer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Analytics execution tuning: how long to poll a platform for completion, how
 * often, and how many times to retry transient adapter/storage failures.
 */
@ConfigurationProperties(prefix = "app.analytics")
public class AnalyticsProperties {

    /** Sleep between platform status polls (ms). */
    private long pollIntervalMs = 2_000;

    /** Max total time to wait for a platform execution to finish before TIMED_OUT (ms). */
    private long pollTimeoutMs = 120_000;

    /** Max retries on transient adapter/storage failures (auth/config errors are not retried). */
    private int maxRetries = 2;

    /** Backoff between retries, multiplied by the attempt number (ms). */
    private long retryBackoffMs = 500;

    public long getPollIntervalMs() { return pollIntervalMs; }
    public void setPollIntervalMs(long pollIntervalMs) { this.pollIntervalMs = pollIntervalMs; }

    public long getPollTimeoutMs() { return pollTimeoutMs; }
    public void setPollTimeoutMs(long pollTimeoutMs) { this.pollTimeoutMs = pollTimeoutMs; }

    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }

    public long getRetryBackoffMs() { return retryBackoffMs; }
    public void setRetryBackoffMs(long retryBackoffMs) { this.retryBackoffMs = retryBackoffMs; }
}
