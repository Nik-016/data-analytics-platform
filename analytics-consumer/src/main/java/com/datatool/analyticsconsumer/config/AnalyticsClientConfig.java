package com.datatool.analyticsconsumer.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/**
 * Provides a load-balanced {@link RestTemplate} so analytics-consumer can call
 * data-service by its Eureka service name ({@code http://data-service/...}).
 */
@Configuration
public class AnalyticsClientConfig {

    @Bean
    @LoadBalanced
    RestTemplate loadBalancedRestTemplate() {
        return new RestTemplate();
    }
}
