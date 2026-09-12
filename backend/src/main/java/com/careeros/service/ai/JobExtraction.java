package com.careeros.service.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record JobExtraction(
        String title,
        String company,
        BigDecimal minExperienceYears,
        BigDecimal maxExperienceYears,
        String educationRequirement,
        List<String> responsibilities,
        List<String> keywords,
        List<ExtractedJobSkill> requiredSkills,
        List<ExtractedJobSkill> preferredSkills
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ExtractedJobSkill(String name, String category) {
    }
}
