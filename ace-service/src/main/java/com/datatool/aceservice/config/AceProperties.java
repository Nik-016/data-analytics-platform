package com.datatool.aceservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ACE (Analytics Calculation Engine) integration settings.
 *
 * <p>ACE is a **custom internal** calculation-pipeline engine — not a 3rd-party
 * platform like KNIME/Tableau/Power BI. The project requirements named the
 * platform "ACE" without expanding it; it is treated here as an internal
 * Analytics Calculation Engine that ingests a dataset, runs a calculation model,
 * and exposes results (see README.md §"ACE" and the Phase 4 report).
 *
 * <p>{@code mock=true} (the default) keeps the service runnable without an ACE
 * backend. Mock mode does **not** call the ACE backend and produces no
 * calculation output (honest: a mock run cannot fabricate analytics results).
 * Set {@code mock=false} + {@code baseUrl} + {@code token} to call the real ACE
 * REST API. NOTE: no actual ACE backend is deployed in this environment, so live
 * integration is **not configured** — real mode will fail cleanly with an
 * "ACE backend unreachable" error until a backend exists at {@code baseUrl}.
 */
@ConfigurationProperties(prefix = "app.ace")
public class AceProperties {

    private boolean mock = true;
    /** ACE calculation-engine backend base URL (internal REST service). */
    private String baseUrl = "http://localhost:9009";
    /** ACE REST API version. */
    private String apiVersion = "v1";
    /** Bearer token for the ACE backend (if it requires auth). */
    private String token;
    /** Calculation model name to run against the dataset. */
    private String model = "default";
    private long connectTimeoutMs = 10_000;
    private long readTimeoutMs = 60_000;
    private long pollIntervalMs = 2_000;
    private long pollTimeoutMs = 120_000;

    public boolean isMock() { return mock; }
    public void setMock(boolean mock) { this.mock = mock; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getApiVersion() { return apiVersion; }
    public void setApiVersion(String apiVersion) { this.apiVersion = apiVersion; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public long getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(long connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }

    public long getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(long readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }

    public long getPollIntervalMs() { return pollIntervalMs; }
    public void setPollIntervalMs(long pollIntervalMs) { this.pollIntervalMs = pollIntervalMs; }

    public long getPollTimeoutMs() { return pollTimeoutMs; }
    public void setPollTimeoutMs(long pollTimeoutMs) { this.pollTimeoutMs = pollTimeoutMs; }
}
