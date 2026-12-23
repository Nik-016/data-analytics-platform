package com.datatool.dataservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.util.List;

/**
 * Upload validation settings for the Data Service. Spring's multipart limits
 * ({@code spring.servlet.multipart.max-file-size}) are a hard backstop enforced
 * before the controller runs; these properties drive the application-level
 * checks (extension allow-list, explicit size message).
 */
@ConfigurationProperties(prefix = "app.data.upload")
public class DataProcessingProperties {

    private DataSize maxFileSize = DataSize.ofMegabytes(10);

    /** Lower-cased at check time, so values here may be any case. */
    private List<String> allowedExtensions = List.of("csv", "xlsx");

    public DataSize getMaxFileSize() { return maxFileSize; }
    public void setMaxFileSize(DataSize maxFileSize) { this.maxFileSize = maxFileSize; }

    public List<String> getAllowedExtensions() { return allowedExtensions; }
    public void setAllowedExtensions(List<String> allowedExtensions) { this.allowedExtensions = allowedExtensions; }
}
