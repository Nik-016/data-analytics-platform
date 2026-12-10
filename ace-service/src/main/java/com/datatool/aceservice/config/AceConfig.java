package com.datatool.aceservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/** Binds {@link AceProperties} and provides a {@link RestTemplate} (with
 *  configured timeouts) for real-mode ACE backend REST calls. */
@Configuration
@EnableConfigurationProperties(AceProperties.class)
public class AceConfig {

    @Bean
    RestTemplate aceRestTemplate(AceProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Math.min(properties.getConnectTimeoutMs(), Integer.MAX_VALUE));
        factory.setReadTimeout((int) Math.min(properties.getReadTimeoutMs(), Integer.MAX_VALUE));
        return new RestTemplate(factory);
    }
}
