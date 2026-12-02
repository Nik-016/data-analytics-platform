package com.datatool.dataservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Binds the Data Service configuration properties into the context. */
@Configuration
@EnableConfigurationProperties({DataProcessingProperties.class, SftpProperties.class})
public class DataProcessingConfig {
}
