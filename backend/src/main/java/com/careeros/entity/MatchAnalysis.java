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
@Table(name = "match_analyses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MatchAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "resume_id", nullable = false)
    private UUID resumeId;

    @Column(name = "job_id", nullable = false)
    private UUID jobId;

    @Column(name = "overall_score", nullable = false)
    private BigDecimal overallScore;

    @Column(name = "semantic_similarity_score", nullable = false)
    private BigDecimal semanticSimilarityScore;

    @Column(name = "required_skill_score", nullable = false)
    private BigDecimal requiredSkillScore;

    @Column(name = "preferred_skill_score", nullable = false)
    private BigDecimal preferredSkillScore;

    @Column(name = "experience_score", nullable = false)
    private BigDecimal experienceScore;

    @Type(JsonType.class)
    @Column(name = "matching_skills", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> matchingSkills = List.of();

    @Type(JsonType.class)
    @Column(name = "missing_required_skills", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> missingRequiredSkills = List.of();

    @Type(JsonType.class)
    @Column(name = "missing_preferred_skills", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> missingPreferredSkills = List.of();

    @Type(JsonType.class)
    @Column(name = "experience_gap_notes", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> experienceGapNotes = List.of();

    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private List<String> recommendations = List.of();

    private String explanation;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
