package com.careeros.service.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record InterviewReportSynthesis(
        List<String> strengths,
        List<String> weaknesses,
        List<String> recommendedTopics,
        List<String> preparationPlan
) {
}
