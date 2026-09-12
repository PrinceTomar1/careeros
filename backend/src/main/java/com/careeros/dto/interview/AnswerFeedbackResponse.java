package com.careeros.dto.interview;

import java.math.BigDecimal;
import java.util.List;

public record AnswerFeedbackResponse(
        BigDecimal correctnessScore,
        BigDecimal technicalDepthScore,
        BigDecimal clarityScore,
        BigDecimal completenessScore,
        List<String> missingConcepts,
        String feedbackText,
        boolean sessionCompleted,
        InterviewQuestionResponse nextQuestion
) {
}
