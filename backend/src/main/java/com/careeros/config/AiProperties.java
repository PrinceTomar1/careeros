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
        int requestTimeoutSeconds,
        Fallback fallback
) {

    /**
     * Optional second OpenAI-compatible endpoint (e.g. a local Ollama server's /v1 API) that
     * answers chat requests when the primary provider rate-limits or is unavailable, so a
     * free-tier daily quota running out degrades answer quality instead of breaking the app.
     * Embeddings never fall back: vectors from two different models aren't comparable.
     */
    public record Fallback(String baseUrl, String apiKey, String chatModel, Integer requestTimeoutSeconds) {

        public boolean enabled() {
            return baseUrl != null && !baseUrl.isBlank() && chatModel != null && !chatModel.isBlank();
        }

        public int timeoutSecondsOrDefault() {
            return requestTimeoutSeconds == null || requestTimeoutSeconds <= 0 ? 120 : requestTimeoutSeconds;
        }
    }

    public boolean fallbackEnabled() {
        return fallback != null && fallback.enabled();
    }
}
