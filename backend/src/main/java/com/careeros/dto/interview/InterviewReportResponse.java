package com.careeros.dto.interview;

import com.careeros.entity.json.TopicScore;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record InterviewReportResponse(
        UUID sessionId,
        BigDecimal overallScore,
        BigDecimal technicalScore,
        BigDecimal communicationScore,
        BigDecimal problemSolvingScore,
        List<TopicScore> topicBreakdown,
        List<String> strengths,
        List<String> weaknesses,
        List<String> recommendedTopics,
        List<String> preparationPlan,
        List<QuestionAnswerFeedbackDto> questions
) {
}
