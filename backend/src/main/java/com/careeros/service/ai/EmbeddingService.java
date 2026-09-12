package com.careeros.service.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;

/**
 * Wraps the raw embedding API call with a Redis cache keyed by content hash,
 * since the same resume/job text or knowledge-base question is often re-embedded
 * (re-analysis, re-seeding) and embeddings never change for identical input.
 */
@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);
    private static final String CACHE_PREFIX = "embedding:v1:";
    private static final Duration CACHE_TTL = Duration.ofDays(7);

    private final OpenAiClient openAiClient;
    private final RedisTemplate<String, Object> redisTemplate;

    public EmbeddingService(OpenAiClient openAiClient, RedisTemplate<String, Object> redisTemplate) {
        this.openAiClient = openAiClient;
        this.redisTemplate = redisTemplate;
    }

    public float[] embed(String text) {
        String key = CACHE_PREFIX + sha256(text);
        try {
            Object cached = redisTemplate.opsForValue().get(key);
            if (cached instanceof List<?> list) {
                float[] result = new float[list.size()];
                for (int i = 0; i < list.size(); i++) {
                    result[i] = ((Number) list.get(i)).floatValue();
                }
                return result;
            }
        } catch (Exception e) {
            log.warn("Redis unavailable for embedding cache read, falling back to live call: {}", e.getMessage());
        }

        float[] embedding = openAiClient.embed(text);

        try {
            redisTemplate.opsForValue().set(key, toBoxed(embedding), CACHE_TTL);
        } catch (Exception e) {
            log.warn("Redis unavailable for embedding cache write: {}", e.getMessage());
        }
        return embedding;
    }

    private static Float[] toBoxed(float[] arr) {
        Float[] boxed = new Float[arr.length];
        for (int i = 0; i < arr.length; i++) boxed[i] = arr[i];
        return boxed;
    }

    public static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
