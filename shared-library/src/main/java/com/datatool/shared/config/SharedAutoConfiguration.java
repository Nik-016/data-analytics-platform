package com.datatool.shared.config;

import com.datatool.shared.security.JwtProperties;
import com.datatool.shared.storage.SftpProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Activates {@link JwtProperties} binding for every service that depends on the
 * shared library.
 *
 * <p>The JWT filter, token provider, exception handler and DTOs are picked up
 * automatically because each service's {@code @SpringBootApplication} declares
 * {@code scanBasePackages = {"com.datatool.<service>", "com.datatool.shared"}}.
 * ConfigurationProperties, however, must be explicitly enabled, which is what
 * this class does.
 */
@Configuration
@EnableConfigurationProperties({JwtProperties.class, SftpProperties.class})
public class SharedAutoConfiguration {
}
