package com.careeros.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "knowledge_chunks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class KnowledgeChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(nullable = false)
    private String content;

    @Column(name = "content_hash", nullable = false, unique = true)
    private String contentHash;

    @Column(nullable = false)
    private String topic;

    @Column(nullable = false)
    private String difficulty;

    private String technology;

    @Column(name = "question_type", nullable = false)
    private String questionType;

    @Column(name = "ideal_answer_notes")
    private String idealAnswerNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
