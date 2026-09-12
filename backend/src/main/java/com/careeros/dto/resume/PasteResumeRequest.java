package com.careeros.dto.resume;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasteResumeRequest(
        @NotBlank @Size(min = 50, max = 20000, message = "Resume text should be between 50 and 20000 characters")
        String text
) {
}
