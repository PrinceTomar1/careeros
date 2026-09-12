package com.careeros.service.ai;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Semantic retrieval over the interview knowledge base: embeds a query, then
 * asks pgvector for the nearest chunks, optionally filtered by topic/type/difficulty.
 * Falls back to progressively looser filters so a session never dead-ends just
 * because the exact topic/difficulty combination has no chunks left.
 */
@Service
public class RagRetrievalService {

    private final EmbeddingService embeddingService;
    private final VectorStore vectorStore;

    public RagRetrievalService(EmbeddingService embeddingService, VectorStore vectorStore) {
        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
    }

    public VectorStore.RetrievedChunk retrieveNextQuestion(
            String queryText, String topic, String difficulty, String questionType, List<UUID> excludeIds) {
        float[] queryEmbedding = embeddingService.embed(queryText);

        List<VectorStore.RetrievedChunk> results = vectorStore.searchKnowledgeChunks(
                queryEmbedding, 1, topic, questionType, difficulty, excludeIds);
        if (!results.isEmpty()) return results.get(0);

        // Relax difficulty
        results = vectorStore.searchKnowledgeChunks(queryEmbedding, 1, topic, questionType, null, excludeIds);
        if (!results.isEmpty()) return results.get(0);

        // Relax question type
        results = vectorStore.searchKnowledgeChunks(queryEmbedding, 1, topic, null, null, excludeIds);
        if (!results.isEmpty()) return results.get(0);

        // Relax topic — pure semantic search over the whole bank
        results = vectorStore.searchKnowledgeChunks(queryEmbedding, 1, null, null, null, excludeIds);
        return results.isEmpty() ? null : results.get(0);
    }

    public List<VectorStore.RetrievedChunk> retrieveTopK(String queryText, int k, String topic, List<UUID> excludeIds) {
        float[] queryEmbedding = embeddingService.embed(queryText);
        return vectorStore.searchKnowledgeChunks(queryEmbedding, k, topic, null, null, excludeIds);
    }
}
