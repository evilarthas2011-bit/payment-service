package com.kuleshov.paymentservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.liquibase")
public record MongoLiquibaseProperties(
        boolean enabled,
        String changeLog
) {
}
