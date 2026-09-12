package com.careeros.dto.resume;

import com.careeros.entity.json.CertificationEntry;
import com.careeros.entity.json.EducationEntry;
import com.careeros.entity.json.ExperienceEntry;
import com.careeros.entity.json.ProjectEntry;

import java.math.BigDecimal;
import java.util.List;

public record UpdateCandidateProfileRequest(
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
