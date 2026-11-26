package com.demo.analytics.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** SFTP connection details for the consumer (same container as data-service). */
@ConfigurationProperties(prefix = "sftp")
public record SftpProps(
        String host,
        int port,
        String user,
        String password,
        String uploadDir,
        String archiveDir) {
}
