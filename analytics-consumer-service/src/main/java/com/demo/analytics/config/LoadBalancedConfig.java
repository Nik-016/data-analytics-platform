package com.demo.analytics.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/**
 * Provides a @LoadBalanced RestTemplate so the consumer can call data-service
 * by its Eureka name (e.g. http://data-service/...) instead of a hard-coded
 * host/port. The load balancer resolves the name to a live instance.
 */
@Configuration
public class LoadBalancedConfig {

    @Bean
    @LoadBalanced
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
