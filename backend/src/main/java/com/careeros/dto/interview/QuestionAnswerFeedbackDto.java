package com.careeros.dto.interview;

import java.math.BigDecimal;

public record QuestionAnswerFeedbackDto(
        int sequenceNumber,
        String questionText,
        String topic,
        String difficulty,
        String answerText,
        BigDecimal correctnessScore,
        String feedbackText
) {
}
