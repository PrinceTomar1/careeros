package com.careeros.service.ai;

import com.careeros.config.AiProperties;
import com.careeros.config.RestClientConfig;
import com.careeros.exception.ApiExceptions.AiServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Drives OpenAiClient against two real local HTTP servers standing in for the primary provider
 * and the fallback (e.g. Gemini and a local Ollama), so status handling, retries and request
 * bodies are exercised exactly as in production.
 */
class OpenAiClientFallbackTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private FakeProvider primary;
    private FakeProvider fallback;

    @BeforeEach
    void start() throws IOException {
        primary = new FakeProvider();
        fallback = new FakeProvider();
    }

    @AfterEach
    void stop() {
        primary.stop();
        fallback.stop();
    }

    private OpenAiClient client(boolean withFallback) {
        AiProperties props = new AiProperties("openai", "primary-key", primary.url(), "primary-model",
                "embed-model", 1536, 10,
                withFallback ? new AiProperties.Fallback(fallback.url(), "", "fallback-model", 10) : null);
        return new OpenAiClient(RestClientConfig.aiRestClient(props.baseUrl(), props.apiKey(), 10), props, objectMapper);
    }

    @Test
    void usesThePrimaryWhenItAnswers() {
        primary.respond(200, completion("{\"from\":\"primary\"}"));

        String answer = client(true).chatJson("sys", "user", 0.1);

        assertThat(answer).isEqualTo("{\"from\":\"primary\"}");
        assertThat(fallback.requests).isEmpty();
        assertThat(primary.authHeaders).containsExactly("Bearer primary-key");
    }

    @Test
    void rateLimitedPrimaryIsAnsweredByTheFallbackWithoutRetrying() throws Exception {
        primary.respond(429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\",\"message\":\"Quota exceeded per day\"}}");
        fallback.respond(200, completion("{\"from\":\"fallback\"}"));

        String answer = client(true).chatJson("sys", "user", 0.1);

        assertThat(answer).isEqualTo("{\"from\":\"fallback\"}");
        assertThat(primary.requests).hasSize(1); // straight to the fallback, no backoff loop
        JsonNode sent = objectMapper.readTree(fallback.requests.get(0));
        assertThat(sent.get("model").asText()).isEqualTo("fallback-model");
        assertThat(sent.get("response_format").get("type").asText()).isEqualTo("json_object");
        assertThat(sent.get("messages").get(1).get("content").asText()).isEqualTo("user");
        assertThat(fallback.authHeaders).containsExactly((String) null); // no key configured -> no header
    }

    @Test
    void primaryOutageFallsBackForFreeFormChatToo() throws Exception {
        primary.respond(503, "{\"error\":\"overloaded\"}");
        fallback.respond(200, completion("Learn Kafka next."));

        String answer = client(true).chatWithHistory(List.of(
                java.util.Map.of("role", "system", "content", "coach"),
                java.util.Map.of("role", "user", "content", "what next?")), 0.4);

        assertThat(answer).isEqualTo("Learn Kafka next.");
        assertThat(objectMapper.readTree(fallback.requests.get(0)).has("response_format")).isFalse();
    }

    @Test
    void authErrorsAreNotMaskedByTheFallback() {
        primary.respond(401, "{\"error\":\"bad key\"}");
        fallback.respond(200, completion("should not be used"));

        assertThatThrownBy(() -> client(true).chatJson("sys", "user", 0.1))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("rejected our API key");
        assertThat(fallback.requests).isEmpty();
    }

    @Test
    void whenBothFailTheUserSeesThePrimaryProblem() {
        primary.respond(429, "{\"error\":\"rate limited\"}");
        fallback.respond(500, "{\"error\":\"model not loaded\"}");

        assertThatThrownBy(() -> client(true).chatJson("sys", "user", 0.1))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("rate-limiting");
    }

    @Test
    void withoutAFallbackQuotaExhaustionFailsFastAsBefore() {
        primary.respond(429, "{\"error\":{\"code\":\"insufficient_quota\"}}");

        assertThatThrownBy(() -> client(false).chatJson("sys", "user", 0.1))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("run out of credits");
        assertThat(primary.requests).hasSize(1);
    }

    @Test
    void embeddingsNeverUseTheFallback() {
        primary.respond(429, "{\"error\":{\"code\":\"insufficient_quota\"}}");
        fallback.respond(200, "{\"data\":[{\"index\":0,\"embedding\":[0.1,0.2]}]}");

        assertThatThrownBy(() -> client(true).embed("text")).isInstanceOf(AiServiceException.class);
        assertThat(fallback.requests).isEmpty();
    }

    @Test
    void fallbackIsDisabledUntilBothUrlAndModelAreSet() {
        assertThat(new AiProperties.Fallback("", "", "", null).enabled()).isFalse();
        assertThat(new AiProperties.Fallback("http://ollama:11434/v1", "", "", null).enabled()).isFalse();
        assertThat(new AiProperties.Fallback("http://ollama:11434/v1", "", "qwen2.5:3b-instruct", null).enabled()).isTrue();
        assertThat(new AiProperties.Fallback("x", "", "y", null).timeoutSecondsOrDefault()).isEqualTo(120);
    }

    private static String completion(String content) {
        try {
            return new ObjectMapper().writeValueAsString(java.util.Map.of(
                    "choices", List.of(java.util.Map.of("message", java.util.Map.of("role", "assistant", "content", content)))));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Minimal OpenAI-compatible endpoint: records requests and replies with a fixed status/body. */
    private static final class FakeProvider {
        final HttpServer server;
        final List<String> requests = new CopyOnWriteArrayList<>();
        final List<String> authHeaders = new CopyOnWriteArrayList<>();
        volatile int status = 500;
        volatile String body = "{}";

        FakeProvider() throws IOException {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                authHeaders.add(exchange.getRequestHeaders().getFirst("Authorization"));
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            });
            server.start();
        }

        void respond(int status, String body) {
            this.status = status;
            this.body = body;
        }

        String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        void stop() {
            server.stop(0);
        }
    }
}
