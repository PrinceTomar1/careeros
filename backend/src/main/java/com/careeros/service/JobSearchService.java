package com.careeros.service;

import com.careeros.dto.job.JobSearchResultDto;
import com.careeros.entity.CandidateProfile;
import com.careeros.entity.CandidateSkill;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.CandidateProfileRepository;
import com.careeros.repository.CandidateSkillRepository;
import com.careeros.repository.SkillRepository;
import com.careeros.service.ai.AdzunaClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class JobSearchService {

    private final AdzunaClient adzunaClient;
    private final CandidateProfileRepository candidateProfileRepository;
    private final CandidateSkillRepository candidateSkillRepository;
    private final SkillRepository skillRepository;

    public JobSearchService(
            AdzunaClient adzunaClient,
            CandidateProfileRepository candidateProfileRepository,
            CandidateSkillRepository candidateSkillRepository,
            SkillRepository skillRepository) {
        this.adzunaClient = adzunaClient;
        this.candidateProfileRepository = candidateProfileRepository;
        this.candidateSkillRepository = candidateSkillRepository;
        this.skillRepository = skillRepository;
    }

    public boolean isConfigured() {
        return adzunaClient.isConfigured();
    }

    public List<JobSearchResultDto> search(String query, String location, int limit) {
        return adzunaClient.search(query, location, limit);
    }

    /**
     * Derives a reasonable job-search query from the candidate's most recent resume —
     * most recent experience title if present, otherwise their top 2-3 skills.
     */
    @Transactional(readOnly = true)
    public String suggestQuery(UUID userId) {
        CandidateProfile profile = candidateProfileRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)
                .orElseThrow(() -> new NotFoundException("Upload or paste a resume first"));

        if (profile.getExperience() != null && !profile.getExperience().isEmpty()) {
            String title = profile.getExperience().get(0).getTitle();
            if (title != null && !title.isBlank()) {
                return title;
            }
        }

        List<CandidateSkill> skills = candidateSkillRepository.findByCandidateProfileId(profile.getId());
        List<CandidateSkill> firstThree = skills.stream().limit(3).toList();
        java.util.Map<java.util.UUID, String> names = SkillNames.byId(skillRepository,
                firstThree.stream().map(CandidateSkill::getSkillId).toList());
        String topSkills = firstThree.stream()
                .map(cs -> names.get(cs.getSkillId()))
                .filter(java.util.Objects::nonNull)
                .reduce((a, b) -> a + " " + b)
                .orElse(null);

        if (topSkills != null && !topSkills.isBlank()) {
            return topSkills + " developer";
        }
        return "software engineer";
    }
}
