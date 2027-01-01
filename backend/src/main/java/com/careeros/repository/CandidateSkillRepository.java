package com.careeros.repository;

import com.careeros.entity.CandidateSkill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;
import java.util.Collection;

public interface CandidateSkillRepository extends JpaRepository<CandidateSkill, UUID> {
    List<CandidateSkill> findByCandidateProfileId(UUID candidateProfileId);
    List<CandidateSkill> findByCandidateProfileIdIn(Collection<UUID> candidateProfileIds);
    /**
     * Deletes right away, as one statement. A derived delete is only queued, and Hibernate runs
     * queued inserts before deletes, so saving a profile with a skill it already had violated the
     * (profile, skill) unique constraint.
     */
    @Modifying
    @Query("delete from CandidateSkill cs where cs.candidateProfileId = :candidateProfileId")
    void deleteByCandidateProfileId(@Param("candidateProfileId") UUID candidateProfileId);
}
