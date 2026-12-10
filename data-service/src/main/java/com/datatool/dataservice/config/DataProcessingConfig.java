package com.datatool.dataservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Binds the Data Service configuration properties into the context.
 *  SftpProperties is registered centrally in SharedAutoConfiguration. */
@Configuration
@EnableConfigurationProperties(DataProcessingProperties.class)
public class DataProcessingConfig {
}
