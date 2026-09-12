package com.careeros.service.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AnswerEvaluation(
        BigDecimal correctnessScore,
        BigDecimal technicalDepthScore,
        BigDecimal clarityScore,
        BigDecimal completenessScore,
        List<String> missingConcepts,
        String feedbackText
) {
}
