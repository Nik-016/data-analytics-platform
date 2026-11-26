package com.demo.data.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SFTP connection details (bound from sftp.* in application.yml, which reads
 * the .env values loaded by run-all.sh). Used by SftpService to push the
 * generated Excel file to the atmoz/sftp container.
 */
@ConfigurationProperties(prefix = "sftp")
public record SftpProps(
        String host,
        int port,
        String user,
        String password,
        String uploadDir,
        String archiveDir) {
}
