package com.datatool.tableauservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tableau Server / Tableau Cloud integration settings. The REST API base is
 * {@code {baseUrl}/api/{apiVersion}/...} and works the same for a self-hosted
 * Tableau Server and for Tableau Cloud — only {@code baseUrl} differs.
 *
 * <p>{@code mock=true} (the default) simulates the publish so the service works
 * without a Tableau site. Mock mode stores the input Excel on shared storage but
 * does NOT call Tableau and produces no dashboard URL (honest: a mock job cannot
 * reach COMPLETED-with-URL). Set {@code mock=false} and provide a Personal Access
 * Token ({@code tokenName}/{@code tokenSecret}) + {@code workbookId}/
 * {@code datasourceId} to call the real Tableau REST API.
 */
@ConfigurationProperties(prefix = "app.tableau")
public class TableauProperties {

    private boolean mock = true;
    private String baseUrl = "https://10ay.online.tableau.com";
    /** Tableau REST API version. */
    private String apiVersion = "3.21";
    /** Site content url used for sign-in (e.g. "myteam"; blank = default site). */
    private String contentUrl;
    /** Site LUID. Optional; obtained from sign-in if blank. */
    private String siteId;
    /** Legacy field retained for the Phase 4 push contract. */
    private String site = "default";
    /** Target project LUID (optional, for publishing). */
    private String projectId;
    /** Pre-published workbook/dashboard template LUID whose view URL is retrieved. */
    private String workbookId;
    /** Configured published datasource LUID to refresh. */
    private String datasourceId;
    /** Specific view LUID whose URL is returned (optional; first view if blank). */
    private String viewId;
    /** Personal Access Token name (service-account sign-in). */
    private String tokenName;
    /** Personal Access Token secret. */
    private String tokenSecret;
    /** Legacy X-Tableau-Auth token (retained for the Phase 4 push contract). */
    private String token;
    private long connectTimeoutMs = 10_000;
    private long readTimeoutMs = 60_000;

    public boolean isMock() { return mock; }
    public void setMock(boolean mock) { this.mock = mock; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getApiVersion() { return apiVersion; }
    public void setApiVersion(String apiVersion) { this.apiVersion = apiVersion; }

    public String getContentUrl() { return contentUrl; }
    public void setContentUrl(String contentUrl) { this.contentUrl = contentUrl; }

    public String getSiteId() { return siteId; }
    public void setSiteId(String siteId) { this.siteId = siteId; }

    public String getSite() { return site; }
    public void setSite(String site) { this.site = site; }

    public String getProjectId() { return projectId; }
    public void setProjectId(String projectId) { this.projectId = projectId; }

    public String getWorkbookId() { return workbookId; }
    public void setWorkbookId(String workbookId) { this.workbookId = workbookId; }

    public String getDatasourceId() { return datasourceId; }
    public void setDatasourceId(String datasourceId) { this.datasourceId = datasourceId; }

    public String getViewId() { return viewId; }
    public void setViewId(String viewId) { this.viewId = viewId; }

    public String getTokenName() { return tokenName; }
    public void setTokenName(String tokenName) { this.tokenName = tokenName; }

    public String getTokenSecret() { return tokenSecret; }
    public void setTokenSecret(String tokenSecret) { this.tokenSecret = tokenSecret; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public long getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(long connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }

    public long getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(long readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
}
