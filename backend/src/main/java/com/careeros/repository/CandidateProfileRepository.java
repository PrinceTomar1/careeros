package com.careeros.repository;

import com.careeros.entity.CandidateProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;
import java.util.Collection;
import java.util.List;

public interface CandidateProfileRepository extends JpaRepository<CandidateProfile, UUID> {
    Optional<CandidateProfile> findByResumeId(UUID resumeId);
    List<CandidateProfile> findByResumeIdIn(Collection<UUID> resumeIds);
    Optional<CandidateProfile> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);
}
