package com.careeros.dto.interview;

import java.time.Instant;
import java.util.UUID;

public record InterviewQuestionResponse(
        UUID id,
        int sequenceNumber,
        String questionText,
        String topic,
        String difficulty,
        String questionType,
        Instant askedAt
) {
}
