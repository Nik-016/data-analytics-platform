package com.datatool.aceservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/** Binds {@link AceProperties} and provides a {@link RestTemplate} for real-mode calls. */
@Configuration
@EnableConfigurationProperties(AceProperties.class)
public class AceConfig {

    @Bean
    RestTemplate aceRestTemplate() {
        return new RestTemplate();
    }
}
