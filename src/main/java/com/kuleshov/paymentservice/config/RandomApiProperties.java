package com.kuleshov.paymentservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.external.random-api")
public record RandomApiProperties(
        String url,
        Duration connectTimeout,
        Duration readTimeout
) {
}
