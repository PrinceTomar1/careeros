package com.careeros.dto.interview;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record StartInterviewRequest(
        @NotNull UUID jobId,
        Integer maxQuestions
) {
}
