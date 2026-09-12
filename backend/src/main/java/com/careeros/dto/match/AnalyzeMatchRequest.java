package com.careeros.dto.match;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AnalyzeMatchRequest(
        @NotNull UUID resumeId,
        @NotNull UUID jobId
) {
}
