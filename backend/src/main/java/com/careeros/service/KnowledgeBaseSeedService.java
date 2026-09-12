package com.careeros.service;

import com.careeros.config.AiProperties;
import com.careeros.entity.KnowledgeChunk;
import com.careeros.entity.KnowledgeDocument;
import com.careeros.repository.KnowledgeChunkRepository;
import com.careeros.repository.KnowledgeDocumentRepository;
import com.careeros.service.ai.EmbeddingService;
import com.careeros.service.ai.VectorStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Seeds the RAG knowledge base (interview question bank) on startup: chunks
 * are the seed questions themselves (already small, self-contained units),
 * embedded once and skipped on subsequent restarts via a content hash so we
 * don't re-spend on embedding calls every time the app boots.
 */
@Component
public class KnowledgeBaseSeedService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseSeedService.class);

    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeChunkRepository chunkRepository;
    private final EmbeddingService embeddingService;
    private final VectorStore vectorStore;
    private final ObjectMapper objectMapper;
    private final AiProperties aiProperties;

    public KnowledgeBaseSeedService(
            KnowledgeDocumentRepository documentRepository,
            KnowledgeChunkRepository chunkRepository,
            EmbeddingService embeddingService,
            VectorStore vectorStore,
            ObjectMapper objectMapper,
            AiProperties aiProperties) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
        this.objectMapper = objectMapper;
        this.aiProperties = aiProperties;
    }

    private record SeedQuestion(
            String topic, String difficulty, String technology, String questionType,
            String content, String idealAnswerNotes) {
    }

    @Override
    public void run(ApplicationArguments args) {
        if (aiProperties.apiKey() == null || aiProperties.apiKey().isBlank()) {
            log.warn("OPENAI_API_KEY is not set — skipping RAG knowledge-base seeding. " +
                    "Interviews will not be able to retrieve questions until this is configured and the app is restarted.");
            return;
        }
        try {
            seed();
        } catch (Exception e) {
            log.error("Knowledge base seeding failed; interviews may have a limited question pool", e);
        }
    }

    private void seed() throws Exception {
        SeedQuestion[] questions = objectMapper.readValue(
                new ClassPathResource("seed/interview_questions.json").getInputStream(), SeedQuestion[].class);

        Map<String, UUID> documentIdByTopic = new HashMap<>();
        int created = 0;
        int skipped = 0;

        for (SeedQuestion q : questions) {
            String contentHash = EmbeddingService.sha256(q.content());
            if (chunkRepository.findByContentHash(contentHash).isPresent()) {
                skipped++;
                continue;
            }

            UUID documentId = documentIdByTopic.computeIfAbsent(q.topic(), topic ->
                    documentRepository.save(KnowledgeDocument.builder()
                            .title(topic + " interview question bank")
                            .topic(topic)
                            .source("seed")
                            .build()).getId());

            KnowledgeChunk chunk = chunkRepository.save(KnowledgeChunk.builder()
                    .documentId(documentId)
                    .content(q.content())
                    .contentHash(contentHash)
                    .topic(q.topic())
                    .difficulty(q.difficulty())
                    .technology(q.technology())
                    .questionType(q.questionType())
                    .idealAnswerNotes(q.idealAnswerNotes())
                    .build());

            float[] embedding = embeddingService.embed(q.content());
            vectorStore.insertKnowledgeChunkEmbedding(chunk.getId(), embedding);
            created++;
        }

        log.info("Knowledge base seeding complete: {} chunks created, {} already present", created, skipped);
    }
}
