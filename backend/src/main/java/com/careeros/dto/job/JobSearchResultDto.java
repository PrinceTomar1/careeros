package com.careeros.dto.job;

import java.math.BigDecimal;

public record JobSearchResultDto(
        String title,
        String company,
        String location,
        String description,
        String applyUrl,
        BigDecimal salaryMin,
        BigDecimal salaryMax,
        String category,
        String createdAt
) {
}
