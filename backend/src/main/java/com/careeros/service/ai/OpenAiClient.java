package com.careeros.service.ai;

import com.careeros.config.AiProperties;
import com.careeros.exception.ApiExceptions.AiServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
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
    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;

    public OpenAiClient(RestClient openAiRestClient, AiProperties aiProperties, ObjectMapper objectMapper) {
        this.restClient = openAiRestClient;
        this.aiProperties = aiProperties;
        this.objectMapper = objectMapper;
    }

    /**
     * Calls chat completions with response_format=json_object and returns the raw JSON text.
     */
    public String chatJson(String systemPrompt, String userPrompt, double temperature) {
        if (aiProperties.apiKey() == null || aiProperties.apiKey().isBlank()) {
            throw new AiServiceException("AI provider is not configured (missing API key). Set OPENAI_API_KEY.");
        }
        Map<String, Object> body = Map.of(
                "model", aiProperties.chatModel(),
                "temperature", temperature,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                )
        );

        try {
            JsonNode response = restClient.post()
                    .uri("/chat/completions")
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null || !response.has("choices") || response.get("choices").isEmpty()) {
                throw new AiServiceException("The AI provider returned an empty response");
            }
            String content = response.get("choices").get(0).get("message").get("content").asText();
            if (content == null || content.isBlank()) {
                throw new AiServiceException("The AI provider returned an empty completion");
            }
            return content;
        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("OpenAI chat completion failed", e);
            throw new AiServiceException(describeFailure(e));
        }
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
            JsonNode response = restClient.post()
                    .uri("/embeddings")
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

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
