package com.kuleshov.paymentservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(
        String jwkSetUri,
        String secret,
        String issuer
) {
}
