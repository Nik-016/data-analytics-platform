package com.datatool.powerbiservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Power BI integration settings. {@code mock=true} (the default) simulates the
 * push so the service works without Azure AD credentials or a Power BI tenant.
 * Set {@code mock=false} and provide {@code baseUrl} + {@code token} to call the
 * real Power BI REST API.
 */
@ConfigurationProperties(prefix = "app.powerbi")
public class PowerbiProperties {

    private boolean mock = true;
    private String baseUrl = "https://api.powerbi.com";
    private String publishPath = "/v1.0/myorg/datasets";
    private String token;
    private String workspace;

    public boolean isMock() { return mock; }
    public void setMock(boolean mock) { this.mock = mock; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getPublishPath() { return publishPath; }
    public void setPublishPath(String publishPath) { this.publishPath = publishPath; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getWorkspace() { return workspace; }
    public void setWorkspace(String workspace) { this.workspace = workspace; }
}
