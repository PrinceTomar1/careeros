package com.careeros.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "careeros.ai")
public record AiProperties(
        String provider,
        String apiKey,
        String baseUrl,
        String chatModel,
        String embeddingModel,
        int embeddingDimensions,
        int requestTimeoutSeconds
) {
}
