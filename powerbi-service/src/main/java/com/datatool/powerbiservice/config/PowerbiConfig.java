package com.datatool.powerbiservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/** Binds {@link PowerbiProperties} and provides a {@link RestTemplate} (with
 *  configured timeouts) for real-mode Power BI / Entra ID REST calls. */
@Configuration
@EnableConfigurationProperties(PowerbiProperties.class)
public class PowerbiConfig {

    @Bean
    RestTemplate powerbiRestTemplate(PowerbiProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Math.min(properties.getConnectTimeoutMs(), Integer.MAX_VALUE));
        factory.setReadTimeout((int) Math.min(properties.getReadTimeoutMs(), Integer.MAX_VALUE));
        return new RestTemplate(factory);
    }
}
