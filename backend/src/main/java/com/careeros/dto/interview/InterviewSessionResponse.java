package com.careeros.dto.interview;

import java.time.Instant;
import java.util.UUID;

public record InterviewSessionResponse(
        UUID id,
        UUID jobId,
        String jobTitle,
        String status,
        String currentDifficulty,
        String currentTopic,
        int maxQuestions,
        int questionsAsked,
        Instant startedAt,
        Instant completedAt,
        InterviewQuestionResponse currentQuestion
) {
}
