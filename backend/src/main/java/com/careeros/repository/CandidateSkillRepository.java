package com.careeros.repository;

import com.careeros.entity.CandidateSkill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;
import java.util.Collection;

public interface CandidateSkillRepository extends JpaRepository<CandidateSkill, UUID> {
    List<CandidateSkill> findByCandidateProfileId(UUID candidateProfileId);
    List<CandidateSkill> findByCandidateProfileIdIn(Collection<UUID> candidateProfileIds);
    void deleteByCandidateProfileId(UUID candidateProfileId);
}
