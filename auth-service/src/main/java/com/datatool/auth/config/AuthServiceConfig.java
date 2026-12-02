package com.datatool.auth.config;

import com.datatool.auth.security.JwtTokenSigner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Auth-service specific beans: password encoder and bootstrap-admin property
 * binding. JWT signing is handled by {@link JwtTokenSigner}.
 */
@Configuration
@EnableConfigurationProperties(BootstrapAdminProperties.class)
public class AuthServiceConfig {

    /** BCrypt with default strength 10. Good balance of cost and CPU on limited hardware. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
