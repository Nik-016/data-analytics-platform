package com.datatool.knimeservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/** Binds {@link KnimeProperties} and provides a {@link RestTemplate} for real-mode calls. */
@Configuration
@EnableConfigurationProperties(KnimeProperties.class)
public class KnimeConfig {

    @Bean
    RestTemplate knimeRestTemplate() {
        return new RestTemplate();
    }
}
