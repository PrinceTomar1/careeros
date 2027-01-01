package com.careeros.service.ai;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Raw JDBC access to the pgvector "vector" columns. Kept outside JPA/Hibernate
 * because mapping a native pgvector type through the ORM adds complexity for
 * no benefit here — these are the only queries that ever touch these columns.
 */
@Component
public class VectorStore {

    private final JdbcTemplate jdbcTemplate;

    public VectorStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public static String toVectorLiteral(float[] embedding) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < embedding.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(embedding[i]);
        }
        sb.append(']');
        return sb.toString();
    }

    /**
     * An embedding UPDATE that matches no row means the entity hasn't been flushed to the database
     * yet. Silently ignoring that once left matches on a 50/100 "no embedding" fallback score, so
     * fail loudly instead.
     */
    private static void requireOneRow(int updated, String what, UUID id) {
        if (updated != 1) {
            throw new IllegalStateException("Embedding update for " + what + " " + id + " matched " + updated
                    + " rows — was the entity saved and flushed before storing its embedding?");
        }
    }

    public void updateCandidateProfileEmbedding(UUID candidateProfileId, float[] embedding) {
        requireOneRow(jdbcTemplate.update(
                "UPDATE candidate_profiles SET embedding = ?::vector WHERE id = ?",
                toVectorLiteral(embedding), candidateProfileId), "candidate profile", candidateProfileId);
    }

    public void updateJobEmbedding(UUID jobId, float[] embedding) {
        requireOneRow(jdbcTemplate.update(
                "UPDATE jobs SET embedding = ?::vector WHERE id = ?",
                toVectorLiteral(embedding), jobId), "job", jobId);
    }

    public void insertKnowledgeChunkEmbedding(UUID chunkId, float[] embedding) {
        requireOneRow(jdbcTemplate.update(
                "UPDATE knowledge_chunks SET embedding = ?::vector WHERE id = ?",
                toVectorLiteral(embedding), chunkId), "knowledge chunk", chunkId);
    }

    /** A stored question whose embedding was never saved. */
    public record UnembeddedChunk(UUID id, String content) {}

    public List<UnembeddedChunk> findKnowledgeChunksWithoutEmbedding() {
        return jdbcTemplate.query(
                "SELECT id, content FROM knowledge_chunks WHERE embedding IS NULL",
                (rs, rowNum) -> new UnembeddedChunk(UUID.fromString(rs.getString("id")), rs.getString("content")));
    }

    /**
     * Cosine similarity (1 - cosine distance) between a candidate profile's resume
     * embedding and a job's embedding. Returns null if either embedding is missing.
     */
    public Double cosineSimilarity(UUID candidateProfileId, UUID jobId) {
        List<Double> result = jdbcTemplate.query(
                """
                SELECT 1 - (c.embedding <=> j.embedding) AS similarity
                FROM candidate_profiles c, jobs j
                WHERE c.id = ? AND j.id = ? AND c.embedding IS NOT NULL AND j.embedding IS NOT NULL
                """,
                (rs, rowNum) -> rs.getDouble("similarity"),
                candidateProfileId, jobId);
        return result.isEmpty() ? null : result.get(0);
    }

    public record RetrievedChunk(
            UUID id, String content, String topic, String difficulty,
            String technology, String questionType, String idealAnswerNotes, double similarity) {
    }

    /**
     * Semantic retrieval over the interview knowledge base, optionally filtered
     * by topic/type/difficulty/technology metadata.
     */
    public List<RetrievedChunk> searchKnowledgeChunks(
            float[] queryEmbedding, int limit, String topic, String questionType,
            String difficulty, List<UUID> excludeIds) {

        StringBuilder sql = new StringBuilder("""
                SELECT id, content, topic, difficulty, technology, question_type, ideal_answer_notes,
                       1 - (embedding <=> ?::vector) AS similarity
                FROM knowledge_chunks
                WHERE 1 = 1
                """);
        List<Object> params = new java.util.ArrayList<>();
        params.add(toVectorLiteral(queryEmbedding));

        if (topic != null && !topic.isBlank()) {
            sql.append(" AND topic = ?");
            params.add(topic);
        }
        if (questionType != null && !questionType.isBlank()) {
            sql.append(" AND question_type = ?");
            params.add(questionType);
        }
        if (difficulty != null && !difficulty.isBlank()) {
            sql.append(" AND difficulty = ?");
            params.add(difficulty);
        }
        if (excludeIds != null && !excludeIds.isEmpty()) {
            sql.append(" AND id NOT IN (")
                    .append(String.join(",", excludeIds.stream().map(id -> "?").toList()))
                    .append(")");
            params.addAll(excludeIds);
        }
        sql.append(" ORDER BY embedding <=> ?::vector LIMIT ?");
        params.add(toVectorLiteral(queryEmbedding));
        params.add(limit);

        return jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new RetrievedChunk(
                UUID.fromString(rs.getString("id")),
                rs.getString("content"),
                rs.getString("topic"),
                rs.getString("difficulty"),
                rs.getString("technology"),
                rs.getString("question_type"),
                rs.getString("ideal_answer_notes"),
                rs.getDouble("similarity")
        ), params.toArray());
    }
}
