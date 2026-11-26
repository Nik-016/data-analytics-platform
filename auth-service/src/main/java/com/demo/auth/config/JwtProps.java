package com.demo.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "jwt")
public record JwtProps(
        String secret,
        long expirationMs,
        String issuer
) {
}
