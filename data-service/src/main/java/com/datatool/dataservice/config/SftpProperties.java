package com.datatool.dataservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SFTP settings for the hand-off of generated files (XLSX reports and the CSV
 * analytics input). When {@code enabled} is false (the default, and the
 * test/dev setting) files are written to a local fallback directory instead so
 * the pipeline works without an SFTP server; such transfers are reported with
 * location {@code LOCAL} and are never presented as a real SFTP transfer.
 *
 * <p>When enabled, the server's host key is verified by default
 * ({@code strictHostKeyChecking=true}) against {@code knownHostsPath}. Turning
 * verification off is only meant for throw-away development servers.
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
    /** Verify the server host key against {@link #knownHostsPath}. Keep true outside local dev. */
    private boolean strictHostKeyChecking = true;
    /** OpenSSH known_hosts file used for host-key verification (e.g. ~/.ssh/known_hosts). */
    private String knownHostsPath;
    private int connectTimeoutMs = 10_000;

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

    public boolean isStrictHostKeyChecking() { return strictHostKeyChecking; }
    public void setStrictHostKeyChecking(boolean strictHostKeyChecking) { this.strictHostKeyChecking = strictHostKeyChecking; }

    public String getKnownHostsPath() { return knownHostsPath; }
    public void setKnownHostsPath(String knownHostsPath) { this.knownHostsPath = knownHostsPath; }

    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int connectTimeoutMs) { this.connectTimeoutMs = connectTimeoutMs; }
}
