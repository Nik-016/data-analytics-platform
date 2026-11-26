package com.demo.data.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Local folder where uploaded CSVs and generated .xlsx files are written
 * before SFTP transfer. Bound from storage.local-dir (default "storage").
 */
@ConfigurationProperties(prefix = "storage")
public record StorageProps(String localDir) {
}
