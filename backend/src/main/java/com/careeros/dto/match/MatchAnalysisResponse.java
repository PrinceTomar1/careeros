package com.careeros.dto.match;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MatchAnalysisResponse(
        UUID id,
        UUID resumeId,
        UUID jobId,
        String jobTitle,
        String jobCompany,
        BigDecimal overallScore,
        BigDecimal semanticSimilarityScore,
        BigDecimal requiredSkillScore,
        BigDecimal preferredSkillScore,
        BigDecimal experienceScore,
        List<String> matchingSkills,
        List<String> missingRequiredSkills,
        List<String> missingPreferredSkills,
        List<String> experienceGapNotes,
        List<String> recommendations,
        String explanation,
        Instant createdAt
) {
}
