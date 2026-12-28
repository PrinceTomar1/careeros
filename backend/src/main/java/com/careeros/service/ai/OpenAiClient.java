package com.careeros.service.ai;

import com.careeros.config.AiProperties;
import com.careeros.config.RestClientConfig;
import com.careeros.exception.ApiExceptions.AiServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Thin wrapper around the OpenAI-compatible Chat Completions and Embeddings APIs.
 * Swapping providers means changing careeros.ai.* properties and, if the wire
 * format differs, this single class.
 */
@Component
public class OpenAiClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiClient.class);

    private final RestClient restClient;
    /** Null unless careeros.ai.fallback is configured. */
    private final RestClient fallbackRestClient;
    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;

    public OpenAiClient(RestClient openAiRestClient, AiProperties aiProperties, ObjectMapper objectMapper) {
        this.restClient = openAiRestClient;
        this.aiProperties = aiProperties;
        this.objectMapper = objectMapper;
        this.fallbackRestClient = aiProperties.fallbackEnabled()
                ? RestClientConfig.aiRestClient(aiProperties.fallback().baseUrl(), aiProperties.fallback().apiKey(),
                        aiProperties.fallback().timeoutSecondsOrDefault())
                : null;
        if (fallbackRestClient != null) {
            log.info("AI chat fallback enabled: {} at {}", aiProperties.fallback().chatModel(),
                    aiProperties.fallback().baseUrl());
        }
    }

    /**
     * Calls chat completions with response_format=json_object and returns the raw JSON text.
     */
    public String chatJson(String systemPrompt, String userPrompt, double temperature) {
        List<Map<String, String>> messages = List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
        );
        return chat(messages, temperature, true);
    }

    /**
     * Free-form multi-turn chat (no JSON mode) for the conversational assistant.
     * `messages` should already include the system prompt as the first entry.
     */
    public String chatWithHistory(List<Map<String, String>> messages, double temperature) {
        return chat(messages, temperature, false);
    }

    private String chat(List<Map<String, String>> messages, double temperature, boolean jsonMode) {
        if (aiProperties.apiKey() == null || aiProperties.apiKey().isBlank()) {
            throw new AiServiceException("AI provider is not configured (missing API key). Set OPENAI_API_KEY.");
        }
        try {
            // With a fallback available, fail over immediately instead of retrying with backoff:
            // free-tier rate limits are usually daily quotas that a few seconds won't fix.
            return complete(restClient, aiProperties.chatModel(), messages, temperature, jsonMode,
                    fallbackRestClient == null);
        } catch (RuntimeException primaryFailure) {
            if (fallbackRestClient == null || !isWorthFallingBack(primaryFailure)) {
                throw toAiServiceException(primaryFailure);
            }
            log.warn("Primary AI provider failed ({}); answering with fallback model {}",
                    shortDescription(primaryFailure), aiProperties.fallback().chatModel());
            try {
                return complete(fallbackRestClient, aiProperties.fallback().chatModel(), messages, temperature,
                        jsonMode, false);
            } catch (RuntimeException fallbackFailure) {
                log.error("Fallback AI provider failed too", fallbackFailure);
                throw toAiServiceException(primaryFailure);
            }
        }
    }

    private String complete(RestClient client, String model, List<Map<String, String>> messages,
                            double temperature, boolean jsonMode, boolean retry) {
        Map<String, Object> body = new java.util.HashMap<>(Map.of(
                "model", model,
                "temperature", temperature,
                "messages", messages
        ));
        if (jsonMode) {
            body.put("response_format", Map.of("type", "json_object"));
        }

        JsonNode response = withRetry(() -> client.post()
                .uri("/chat/completions")
                .body(body)
                .retrieve()
                .body(JsonNode.class), retry);

        if (response == null || !response.has("choices") || response.get("choices").isEmpty()) {
            throw new AiServiceException("The AI provider returned an empty response");
        }
        String content = response.get("choices").get(0).get("message").get("content").asText();
        if (content == null || content.isBlank()) {
            throw new AiServiceException("The AI provider returned an empty completion");
        }
        return content;
    }

    /** Rate limits, provider outages and network failures; never auth or request errors. */
    private static boolean isWorthFallingBack(RuntimeException e) {
        if (e instanceof HttpStatusCodeException http) {
            return http.getStatusCode().value() == 429 || http.getStatusCode().is5xxServerError();
        }
        return e instanceof ResourceAccessException || e instanceof AiServiceException;
    }

    private static String shortDescription(RuntimeException e) {
        return e instanceof HttpStatusCodeException http ? "HTTP " + http.getStatusCode().value() : e.getClass().getSimpleName();
    }

    private AiServiceException toAiServiceException(RuntimeException e) {
        if (e instanceof AiServiceException ai) {
            return ai;
        }
        log.error("OpenAI chat completion failed", e);
        return new AiServiceException(describeFailure(e));
    }

    /**
     * Retries transient failures (rate limiting, 5xx) with a short backoff.
     * Never retries quota exhaustion (429 + insufficient_quota) or auth errors —
     * those won't resolve themselves on a retry.
     */
    private <T> T withRetry(java.util.function.Supplier<T> call) {
        return withRetry(call, true);
    }

    private <T> T withRetry(java.util.function.Supplier<T> call, boolean retry) {
        int maxAttempts = retry ? 3 : 1;
        RuntimeException lastError = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return call.get();
            } catch (HttpStatusCodeException e) {
                lastError = e;
                boolean isQuotaExhausted = e.getStatusCode().value() == 429
                        && e.getResponseBodyAsString().contains("insufficient_quota");
                boolean isRetryable = !isQuotaExhausted
                        && (e.getStatusCode().value() == 429 || e.getStatusCode().is5xxServerError());
                if (!isRetryable || attempt == maxAttempts) {
                    throw e;
                }
                long backoffMs = 2000L * attempt;
                log.warn("AI provider call failed with {} (attempt {}/{}), retrying in {}ms",
                        e.getStatusCode(), attempt, maxAttempts, backoffMs);
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
        throw lastError;
    }

    public float[] embed(String text) {
        return embedBatch(List.of(text)).get(0);
    }

    public List<float[]> embedBatch(List<String> texts) {
        if (aiProperties.apiKey() == null || aiProperties.apiKey().isBlank()) {
            throw new AiServiceException("AI provider is not configured (missing API key). Set OPENAI_API_KEY.");
        }
        Map<String, Object> body = Map.of(
                "model", aiProperties.embeddingModel(),
                "input", texts,
                "dimensions", aiProperties.embeddingDimensions()
        );

        try {
            JsonNode response = withRetry(() -> restClient.post()
                    .uri("/embeddings")
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class));

            if (response == null || !response.has("data")) {
                throw new AiServiceException("The AI provider returned no embedding data");
            }

            List<JsonNode> items = new java.util.ArrayList<>();
            response.get("data").forEach(items::add);
            items.sort((a, b) -> Integer.compare(a.get("index").asInt(), b.get("index").asInt()));
            return items.stream()
                    .map(item -> toFloatArray(item.get("embedding")))
                    .toList();
        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("OpenAI embedding call failed", e);
            throw new AiServiceException(describeFailure(e));
        }
    }

    private String describeFailure(Exception e) {
        if (e instanceof HttpStatusCodeException httpError) {
            HttpStatusCode status = httpError.getStatusCode();
            String body = httpError.getResponseBodyAsString();
            if (status.value() == 429 && body.contains("insufficient_quota")) {
                return "The AI provider account has run out of credits. Add billing credits at "
                        + "platform.openai.com and try again.";
            }
            if (status.value() == 429) {
                return "The AI provider is rate-limiting requests right now. Please try again in a moment.";
            }
            if (status.value() == 401) {
                return "The AI provider rejected our API key. Check OPENAI_API_KEY and try again.";
            }
            if (status.is5xxServerError()) {
                return "The AI provider is temporarily unavailable. Please try again shortly.";
            }
        }
        return "Failed to reach the AI provider. Please try again.";
    }

    private float[] toFloatArray(JsonNode arrayNode) {
        float[] result = new float[arrayNode.size()];
        for (int i = 0; i < arrayNode.size(); i++) {
            result[i] = (float) arrayNode.get(i).asDouble();
        }
        return result;
    }
}
