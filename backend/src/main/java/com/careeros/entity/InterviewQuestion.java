package com.careeros.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "interview_questions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InterviewQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "knowledge_chunk_id")
    private UUID knowledgeChunkId;

    @Column(name = "sequence_number", nullable = false)
    private Integer sequenceNumber;

    @Column(name = "question_text", nullable = false)
    private String questionText;

    private String topic;

    @Column(nullable = false)
    private String difficulty;

    @Column(name = "question_type", nullable = false)
    private String questionType;

    @Column(name = "asked_at", nullable = false, updatable = false)
    private Instant askedAt;

    @PrePersist
    void onCreate() {
        askedAt = Instant.now();
    }
}
