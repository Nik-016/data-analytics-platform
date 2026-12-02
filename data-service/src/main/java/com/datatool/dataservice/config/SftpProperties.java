package com.datatool.dataservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SFTP settings for uploading generated XLSX reports. When {@code enabled} is
 * false (the default, and the test/dev setting), reports are written to a local
 * fallback directory instead so the pipeline works without an SFTP server.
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
}
