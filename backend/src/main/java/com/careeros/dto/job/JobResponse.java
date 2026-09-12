package com.careeros.dto.job;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record JobResponse(
        UUID id,
        String title,
        String company,
        String rawDescription,
        BigDecimal minExperienceYears,
        BigDecimal maxExperienceYears,
        String educationRequirement,
        List<JobSkillDto> skills,
        List<String> responsibilities,
        List<String> keywords,
        Instant createdAt
) {
}
