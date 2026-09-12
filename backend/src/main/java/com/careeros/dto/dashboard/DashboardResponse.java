package com.careeros.dto.dashboard;

import java.math.BigDecimal;
import java.util.List;

public record DashboardResponse(
        BigDecimal latestMatchScore,
        int jobsAnalyzedCount,
        int interviewsCompletedCount,
        BigDecimal averageInterviewScore,
        List<String> topSkillGaps,
        List<RecentMatch> recentMatches,
        List<RecentInterview> recentInterviews
) {
    public record RecentMatch(java.util.UUID matchId, java.util.UUID jobId, String jobTitle, String jobCompany, BigDecimal overallScore, java.time.Instant createdAt) {
    }

    public record RecentInterview(java.util.UUID sessionId, String jobTitle, String status, BigDecimal overallScore, java.time.Instant startedAt) {
    }
}
