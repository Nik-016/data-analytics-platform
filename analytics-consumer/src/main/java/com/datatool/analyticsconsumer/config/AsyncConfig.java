package com.datatool.analyticsconsumer.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Enables {@code @Async} and provides the executor used by analytics dispatch.
 *
 * <p>{@code app.analytics.async.sync=true} runs "async" methods synchronously on
 * the calling thread — used in tests for deterministic behaviour. In production
 * a thread pool is used.
 */
@Configuration
@EnableAsync
@EnableConfigurationProperties(AnalyticsProperties.class)
public class AsyncConfig {

    @Bean(name = "analyticsTaskExecutor")
    public TaskExecutor analyticsTaskExecutor(
            @Value("${app.analytics.async.sync:false}") boolean sync,
            @Value("${app.analytics.async.pool-size:2}") int poolSize) {
        if (sync) {
            return new SyncTaskExecutor();
        }
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(poolSize);
        executor.setMaxPoolSize(poolSize);
        executor.setThreadNamePrefix("analytics-");
        executor.initialize();
        return executor;
    }
}
