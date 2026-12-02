package com.datatool.aceservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ACE integration settings. {@code mock=true} (the default) simulates a
 * calculation-pipeline run so the service works without an ACE backend.
 * Set {@code mock=false} and provide {@code baseUrl} + {@code token} to call the
 * real ACE REST API.
 *
 * <p>"ACE" is treated here as a custom internal Analytics Calculation Engine
 * (ingest a dataset, run a calculation model, expose results). The project
 * requirements named the platform "ACE" without expanding it; this assumption is
 * stated explicitly in the Phase 4 report and can be revised.
 */
@ConfigurationProperties(prefix = "app.ace")
public class AceProperties {

    private boolean mock = true;
    private String baseUrl = "http://localhost:9009";
    private String token;
    private String model = "default";

    public boolean isMock() { return mock; }
    public void setMock(boolean mock) { this.mock = mock; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
}
