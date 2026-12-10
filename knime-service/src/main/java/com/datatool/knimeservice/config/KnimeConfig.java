package com.datatool.knimeservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/** Binds {@link KnimeProperties} and provides a {@link RestTemplate} (with
 *  configured timeouts) for real-mode KNIME Server REST calls. */
@Configuration
@EnableConfigurationProperties(KnimeProperties.class)
public class KnimeConfig {

    @Bean
    RestTemplate knimeRestTemplate(KnimeProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Math.min(properties.getConnectTimeoutMs(), Integer.MAX_VALUE));
        factory.setReadTimeout((int) Math.min(properties.getReadTimeoutMs(), Integer.MAX_VALUE));
        return new RestTemplate(factory);
    }
}
