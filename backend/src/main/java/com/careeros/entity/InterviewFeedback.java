package com.careeros.entity;

import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "interview_feedback")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InterviewFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "answer_id", nullable = false, unique = true)
    private UUID answerId;

    @Column(name = "correctness_score", nullable = false)
    private BigDecimal correctnessScore;

    @Column(name = "technical_depth_score", nullable = false)
    private BigDecimal technicalDepthScore;

    @Column(name = "clarity_score", nullable = false)
    private BigDecimal clarityScore;

    @Column(name = "completeness_score", nullable = false)
    private BigDecimal completenessScore;

    @Type(JsonType.class)
    @Column(name = "missing_concepts", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> missingConcepts = List.of();

    @Column(name = "feedback_text", nullable = false)
    private String feedbackText;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
