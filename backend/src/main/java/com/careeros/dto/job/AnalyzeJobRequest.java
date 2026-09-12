package com.careeros.dto.job;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnalyzeJobRequest(
        String title,
        String company,
        @NotBlank @Size(min = 50, max = 20000, message = "Job description should be between 50 and 20000 characters")
        String description
) {
}
