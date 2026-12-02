package com.datatool.powerbiservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/** Binds {@link PowerbiProperties} and provides a {@link RestTemplate} for real-mode calls. */
@Configuration
@EnableConfigurationProperties(PowerbiProperties.class)
public class PowerbiConfig {

    @Bean
    RestTemplate powerbiRestTemplate() {
        return new RestTemplate();
    }
}
