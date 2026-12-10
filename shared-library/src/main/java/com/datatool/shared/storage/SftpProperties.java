package com.datatool.shared.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SFTP/storage settings for file persistence (reports and analytics input/output).
 * Shared by data-service and analytics-consumer. When {@code enabled} is false
 * (the default, and the test/dev setting), files are written to a local fallback
 * directory instead so the pipeline works without an SFTP server.
 */
@ConfigurationProperties(prefix = "app.sftp")
public class SftpProperties {

    private boolean enabled = false;
    private String host;
    private int port = 22;
    private String user;
    private String password;
    private String privateKeyPath;
    private String baseDir = "/data-analytics/reports";
    private String localFallbackDir = "/tmp/datatool-reports";
    /** Host-key verification: "no" (dev, insecure), "strict" (prod, needs knownHostsPath), "accept-new". */
    private String hostKeyVerification = "no";
    /** Path to a known_hosts file; required when hostKeyVerification is strict/accept-new. */
    private String knownHostsPath;
    /** Max SFTP operation attempts on transient connection/transfer failures. */
    private int maxAttempts = 3;
    /** Backoff between retries, multiplied by the attempt number (ms). */
    private long backoffMs = 500;
    /** SFTP connect timeout (ms). */
    private int connectTimeout = 10_000;
    /** SFTP channel/session timeout (ms). */
    private int sessionTimeout = 10_000;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public String getUser() { return user; }
    public void setUser(String user) { this.user = user; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getPrivateKeyPath() { return privateKeyPath; }
    public void setPrivateKeyPath(String privateKeyPath) { this.privateKeyPath = privateKeyPath; }

    public String getBaseDir() { return baseDir; }
    public void setBaseDir(String baseDir) { this.baseDir = baseDir; }

    public String getLocalFallbackDir() { return localFallbackDir; }
    public void setLocalFallbackDir(String localFallbackDir) { this.localFallbackDir = localFallbackDir; }

    public String getHostKeyVerification() { return hostKeyVerification; }
    public void setHostKeyVerification(String hostKeyVerification) { this.hostKeyVerification = hostKeyVerification; }

    public String getKnownHostsPath() { return knownHostsPath; }
    public void setKnownHostsPath(String knownHostsPath) { this.knownHostsPath = knownHostsPath; }

    public int getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(int maxAttempts) { this.maxAttempts = maxAttempts; }

    public long getBackoffMs() { return backoffMs; }
    public void setBackoffMs(long backoffMs) { this.backoffMs = backoffMs; }

    public int getConnectTimeout() { return connectTimeout; }
    public void setConnectTimeout(int connectTimeout) { this.connectTimeout = connectTimeout; }

    public int getSessionTimeout() { return sessionTimeout; }
    public void setSessionTimeout(int sessionTimeout) { this.sessionTimeout = sessionTimeout; }
}
