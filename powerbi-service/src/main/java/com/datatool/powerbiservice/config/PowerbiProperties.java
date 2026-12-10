package com.datatool.powerbiservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Power BI integration settings. Authentication uses the Microsoft Entra ID
 * (Azure AD) **client credentials** flow with a service principal
 * ({@code tenantId/clientId/clientSecret}); the acquired bearer token authorizes
 * the Power BI REST API.
 *
 * <p>{@code mock=true} (the default) simulates the publish so the service works
 * without Entra ID credentials or a Power BI tenant. Mock mode does NOT call
 * Power BI and produces no report URL or PDF (honest: a mock job cannot reach
 * COMPLETED-with-URL). Set {@code mock=false} and provide the Entra ID service
 * principal + {@code workspaceId/datasetId/reportId} to call the real Power BI
 * REST API.
 */
@ConfigurationProperties(prefix = "app.powerbi")
public class PowerbiProperties {

    private boolean mock = true;
    /** Power BI REST API base. */
    private String baseUrl = "https://api.powerbi.com";
    /** Microsoft Entra ID OAuth2 endpoint base. */
    private String loginUrl = "https://login.microsoftonline.com";
    /** Entra ID tenant id. */
    private String tenantId;
    /** Entra ID app registration (service principal) client id. */
    private String clientId;
    /** Entra ID client secret (secure client auth). */
    private String clientSecret;
    /** Power BI workspace (group) id. */
    private String workspaceId;
    /** Legacy workspace field retained for the Phase 4 push contract. */
    private String workspace;
    /** Configured semantic model / dataset id to refresh. */
    private String datasetId;
    /** Table name when pushing rows into a push dataset (optional). */
    private String tableName;
    /** Configured report id whose URL is retrieved. */
    private String reportId;
    /** Enable PDF export (requires the report on Premium/PPU capacity). */
    private boolean exportEnabled = false;
    private long refreshTimeoutMs = 60_000;
    private long exportTimeoutMs = 120_000;
    private long connectTimeoutMs = 10_000;
    private long readTimeoutMs = 60_000;
    /** Legacy publish path retained for the Phase 4 push contract. */
    private String publishPath = "/v1.0/myorg/datasets";
    /** Legacy bearer token retained for the Phase 4 push contract. */
    private String token;

    public boolean isMock() { return mock; }
    public void setMock(boolean mock) { this.mock = mock; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getLoginUrl() { return loginUrl; }
    public void setLoginUrl(String loginUrl) { this.loginUrl = loginUrl; }

    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }

    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }

    public String getClientSecret() { return clientSecret; }
    public void setClientSecret(String clientSecret) { this.clientSecret = clientSecret; }

    public String getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(String workspaceId) { this.workspaceId = workspaceId; }

    public String getWorkspace() { return workspace; }
    public void setWorkspace(String workspace) { this.workspace = workspace; }

    public String getDatasetId() { return datasetId; }
    public void setDatasetId(String datasetId) { this.datasetId = datasetId; }

    public String getTableName() { return tableName; }
    public void setTableName(String tableName) { this.tableName = tableName; }

    public String getReportId() { return reportId; }
    public void setReportId(String reportId) { this.reportId = reportId; }

    public boolean isExportEnabled() { return exportEnabled; }
    public void setExportEnabled(boolean exportEnabled) { this.exportEnabled = exportEnabled; }

    public long getRefreshTimeoutMs() { return refreshTimeoutMs; }
    public void setRefreshTimeoutMs(long refreshTimeoutMs) { this.refreshTimeoutMs = refreshTimeoutMs; }

    public long getExportTimeoutMs() { return exportTimeoutMs; }
    public void setExportTimeoutMs(long exportTimeoutMs) { this.exportTimeoutMs = exportTimeoutMs; }

    public long getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(long connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }

    public long getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(long readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }

    public String getPublishPath() { return publishPath; }
    public void setPublishPath(String publishPath) { this.publishPath = publishPath; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
}
