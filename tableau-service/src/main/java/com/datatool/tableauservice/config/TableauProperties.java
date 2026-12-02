package com.datatool.tableauservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tableau integration settings. {@code mock=true} (the default) simulates
 * datasource publishing so the service works without a Tableau Server / Cloud
 * site. Set {@code mock=false} and provide {@code baseUrl} + {@code site} +
 * {@code token} to call the real Tableau REST API.
 */
@ConfigurationProperties(prefix = "app.tableau")
public class TableauProperties {

    private boolean mock = true;
    private String baseUrl = "https://10ay.online.tableau.com";
    private String site = "default";
    private String token;        // X-Tableau-Auth token (from sign-in) or PAT
    private String contentUrl;   // site content url, e.g. "myteam"

    public boolean isMock() { return mock; }
    public void setMock(boolean mock) { this.mock = mock; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getSite() { return site; }
    public void setSite(String site) { this.site = site; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getContentUrl() { return contentUrl; }
    public void setContentUrl(String contentUrl) { this.contentUrl = contentUrl; }
}
