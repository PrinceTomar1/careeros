package com.careeros.service.ai;

import com.careeros.entity.json.CertificationEntry;
import com.careeros.entity.json.EducationEntry;
import com.careeros.entity.json.ExperienceEntry;
import com.careeros.entity.json.ProjectEntry;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ResumeExtraction(
        String summary,
        List<EducationEntry> education,
        List<ExperienceEntry> experience,
        List<ProjectEntry> projects,
        List<CertificationEntry> certifications,
        List<String> achievements,
        BigDecimal totalExperienceYears,
        List<ExtractedSkill> skills
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExtractedSkill(String name, String category, String proficiency, String evidence) {
    }
}
