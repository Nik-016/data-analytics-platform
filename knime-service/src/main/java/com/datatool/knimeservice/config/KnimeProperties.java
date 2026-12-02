package com.datatool.knimeservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * KNIME integration settings. {@code mock=true} (the default) simulates workflow
 * execution so the service works without a KNIME Server. Set {@code mock=false}
 * and provide {@code baseUrl} + credentials to call the real KNIME Server REST API.
 */
@ConfigurationProperties(prefix = "app.knime")
public class KnimeProperties {

    private boolean mock = true;
    private String baseUrl = "http://localhost:8080/knime";
    private String workflowPath = "/Users/daia/DataLoad";
    private String user;
    private String password;

    public boolean isMock() { return mock; }
    public void setMock(boolean mock) { this.mock = mock; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public String getWorkflowPath() { return workflowPath; }
    public void setWorkflowPath(String workflowPath) { this.workflowPath = workflowPath; }

    public String getUser() { return user; }
    public void setUser(String user) { this.user = user; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
