package com.careeros.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "interview_sessions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InterviewSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "job_id")
    private UUID jobId;

    @Column(name = "resume_id")
    private UUID resumeId;

    @Column(nullable = false)
    private String status;

    @Column(name = "current_difficulty", nullable = false)
    private String currentDifficulty;

    @Column(name = "current_topic")
    private String currentTopic;

    @Column(name = "max_questions", nullable = false)
    private Integer maxQuestions;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    void onCreate() {
        startedAt = Instant.now();
    }
}
