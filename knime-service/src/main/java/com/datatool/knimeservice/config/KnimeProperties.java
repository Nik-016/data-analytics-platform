package com.datatool.knimeservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * KNIME Server integration settings. {@code mock=true} (the default) simulates
 * workflow execution so the service works without a KNIME Server — mock mode
 * stores the input Excel on shared storage but does NOT call KNIME and produces
 * no real output (honest: a mock job cannot reach COMPLETED-with-output).
 *
 * <p>Set {@code mock=false} + {@code baseUrl/user/password} to call the real
 * KNIME Server REST API v4 ({@code /rest/v4/repository/{workflow}:execution}).
 * The workflow reads its input Excel from shared storage ({@code input-file-name})
 * and writes its output to shared storage ({@code output-file-name}).
 */
@ConfigurationProperties(prefix = "app.knime")
public class KnimeProperties {

    private boolean mock = true;
    private String baseUrl = "http://localhost:8080/knime";
    private String workflowPath = "/Users/daia/DataLoad";
    private String user;
    private String password;
    /** Filename the workflow reads the input Excel as (shared storage). */
    private String inputFileName = "input.xlsx";
    /** Filename the workflow writes its output as (shared storage). */
    private String outputFileName = "output.xlsx";
    /** Outbound REST connect timeout (ms). */
    private long connectTimeoutMs = 10_000;
    /** Outbound REST read timeout (ms). */
    private long readTimeoutMs = 60_000;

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

    public String getInputFileName() { return inputFileName; }
    public void setInputFileName(String inputFileName) { this.inputFileName = inputFileName; }

    public String getOutputFileName() { return outputFileName; }
    public void setOutputFileName(String outputFileName) { this.outputFileName = outputFileName; }

    public long getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(long connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }

    public long getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(long readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
}
