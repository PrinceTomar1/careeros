package com.careeros.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "jobs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Job {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    private String title;

    private String company;

    @Column(name = "raw_description", nullable = false)
    private String rawDescription;

    @Column(name = "source_type", nullable = false)
    private String sourceType;

    @Column(name = "min_experience_years")
    private BigDecimal minExperienceYears;

    @Column(name = "max_experience_years")
    private BigDecimal maxExperienceYears;

    @Column(name = "education_requirement")
    private String educationRequirement;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
