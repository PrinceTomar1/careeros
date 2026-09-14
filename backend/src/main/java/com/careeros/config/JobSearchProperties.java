package com.careeros.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "careeros.job-search")
public record JobSearchProperties(
        String provider,
        String appId,
        String appKey,
        String country,
        String baseUrl
) {
}
