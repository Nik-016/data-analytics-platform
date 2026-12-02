package com.datatool.gateway.security;

import com.datatool.shared.security.JwtProperties;
import com.datatool.shared.security.JwtTokenProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the shared {@link JwtTokenProvider} into the reactive gateway WITHOUT
 * scanning the rest of the shared package (which contains servlet-only beans).
 *
 * <p>{@code JwtTokenProvider} only needs the public key and jjwt - both
 * available here. The gateway calls {@code parse}/{@code isValid} only; the
 * servlet {@code authenticate} helper is never invoked from a reactive context.
 */
@Configuration
@EnableConfigurationProperties({JwtProperties.class, GatewaySecurityProperties.class})
public class GatewayJwtConfig {

    @Bean
    public JwtTokenProvider jwtTokenProvider(JwtProperties properties) {
        return new JwtTokenProvider(properties);
    }
}
