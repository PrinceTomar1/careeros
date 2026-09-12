package com.careeros.entity;

import com.careeros.entity.json.TopicScore;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "interview_session_reports")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InterviewSessionReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "session_id", nullable = false, unique = true)
    private UUID sessionId;

    @Column(name = "overall_score", nullable = false)
    private BigDecimal overallScore;

    @Column(name = "technical_score", nullable = false)
    private BigDecimal technicalScore;

    @Column(name = "communication_score", nullable = false)
    private BigDecimal communicationScore;

    @Column(name = "problem_solving_score", nullable = false)
    private BigDecimal problemSolvingScore;

    @Type(JsonType.class)
    @Column(name = "topic_breakdown", columnDefinition = "jsonb")
    @Builder.Default
    private List<TopicScore> topicBreakdown = List.of();

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private List<String> strengths = List.of();

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private List<String> weaknesses = List.of();

    @Type(JsonType.class)
    @Column(name = "recommended_topics", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> recommendedTopics = List.of();

    @Type(JsonType.class)
    @Column(name = "preparation_plan", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> preparationPlan = List.of();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
