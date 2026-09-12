package com.careeros.dto.resume;

import com.careeros.entity.json.CertificationEntry;
import com.careeros.entity.json.EducationEntry;
import com.careeros.entity.json.ExperienceEntry;
import com.careeros.entity.json.ProjectEntry;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ResumeResponse(
        UUID id,
        UUID candidateProfileId,
        String originalFilename,
        String rawText,
        String status,
        Instant createdAt,
        String summary,
        List<EducationEntry> education,
        List<ExperienceEntry> experience,
        List<ProjectEntry> projects,
        List<CertificationEntry> certifications,
        List<String> achievements,
        BigDecimal totalExperienceYears,
        List<CandidateSkillDto> skills
) {
}
