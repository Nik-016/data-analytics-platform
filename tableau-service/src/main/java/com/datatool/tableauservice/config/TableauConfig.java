package com.datatool.tableauservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/** Binds {@link TableauProperties} and provides a {@link RestTemplate} for real-mode calls. */
@Configuration
@EnableConfigurationProperties(TableauProperties.class)
public class TableauConfig {

    @Bean
    RestTemplate tableauRestTemplate() {
        return new RestTemplate();
    }
}
