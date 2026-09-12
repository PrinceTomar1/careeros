package com.careeros.repository;

import com.careeros.entity.MatchAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MatchAnalysisRepository extends JpaRepository<MatchAnalysis, UUID> {
    List<MatchAnalysis> findByUserIdOrderByCreatedAtDesc(UUID userId);
    Optional<MatchAnalysis> findByIdAndUserId(UUID id, UUID userId);
    Optional<MatchAnalysis> findFirstByUserIdAndJobIdOrderByCreatedAtDesc(UUID userId, UUID jobId);
}
