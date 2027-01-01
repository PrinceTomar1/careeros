package com.careeros.service;

import com.careeros.config.AiProperties;
import com.careeros.entity.KnowledgeChunk;
import com.careeros.entity.KnowledgeDocument;
import com.careeros.repository.KnowledgeChunkRepository;
import com.careeros.repository.KnowledgeDocumentRepository;
import com.careeros.service.ai.EmbeddingService;
import com.careeros.service.ai.VectorStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** Startup seeding of the real question bank: what it costs when nothing is new, and what it repairs. */
class KnowledgeBaseSeedServiceTest {

    private final KnowledgeDocumentRepository documents = mock(KnowledgeDocumentRepository.class);
    private final KnowledgeChunkRepository chunks = mock(KnowledgeChunkRepository.class);
    private final EmbeddingService embeddings = mock(EmbeddingService.class);
    private final VectorStore vectorStore = mock(VectorStore.class);
    private final AiProperties aiProperties = mock(AiProperties.class);
    private final KnowledgeBaseSeedService service = new KnowledgeBaseSeedService(
            documents, chunks, embeddings, vectorStore, new ObjectMapper(), aiProperties);

    private final List<String> bankHashes = new ArrayList<>();

    @BeforeEach
    void loadBank() throws Exception {
        JsonNode bank = new ObjectMapper().readTree(new ClassPathResource("seed/interview_questions.json").getInputStream());
        bank.forEach(q -> bankHashes.add(EmbeddingService.sha256(q.get("content").asText())));
        when(aiProperties.apiKey()).thenReturn("key");
        when(embeddings.embed(anyString())).thenReturn(new float[]{1f});
        when(vectorStore.findKnowledgeChunksWithoutEmbedding()).thenReturn(List.of());
        when(documents.save(any())).thenAnswer(inv -> {
            KnowledgeDocument document = inv.getArgument(0);
            document.setId(UUID.randomUUID());
            return document;
        });
        when(chunks.save(any())).thenAnswer(inv -> {
            KnowledgeChunk chunk = inv.getArgument(0);
            chunk.setId(UUID.randomUUID());
            return chunk;
        });
    }

    @Test
    void whenEveryQuestionIsStoredStartupCostsTwoQueries() {
        when(chunks.findAllContentHashes()).thenReturn(bankHashes);

        service.run(null);

        verify(chunks, times(1)).findAllContentHashes();
        verify(vectorStore, times(1)).findKnowledgeChunksWithoutEmbedding();
        verifyNoMoreInteractions(chunks, documents, vectorStore);
        verify(embeddings, never()).embed(anyString());
    }

    @Test
    void onlyMissingQuestionsAreAddedAndEmbedded() {
        assertThat(bankHashes.size()).isGreaterThan(100);
        when(chunks.findAllContentHashes()).thenReturn(bankHashes.subList(0, bankHashes.size() - 3));

        service.run(null);

        verify(chunks, times(3)).save(any());
        verify(vectorStore, times(3)).insertKnowledgeChunkEmbedding(any(), any());
    }

    @Test
    void aStoredQuestionWithoutAnEmbeddingIsRepaired() {
        UUID broken = UUID.randomUUID();
        when(chunks.findAllContentHashes()).thenReturn(bankHashes);
        when(vectorStore.findKnowledgeChunksWithoutEmbedding())
                .thenReturn(List.of(new VectorStore.UnembeddedChunk(broken, "Two numbers that add up?")));

        service.run(null);

        verify(embeddings).embed("Two numbers that add up?");
        verify(vectorStore).insertKnowledgeChunkEmbedding(broken, new float[]{1f});
        verify(chunks, never()).save(any());
    }
}
