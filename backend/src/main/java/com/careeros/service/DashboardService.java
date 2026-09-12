package com.careeros.service;

import com.careeros.dto.dashboard.DashboardResponse;
import com.careeros.entity.InterviewSession;
import com.careeros.entity.InterviewSessionReport;
import com.careeros.entity.Job;
import com.careeros.entity.MatchAnalysis;
import com.careeros.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final MatchAnalysisRepository matchAnalysisRepository;
    private final JobRepository jobRepository;
    private final InterviewSessionRepository interviewSessionRepository;
    private final InterviewSessionReportRepository reportRepository;

    public DashboardService(
            MatchAnalysisRepository matchAnalysisRepository,
            JobRepository jobRepository,
            InterviewSessionRepository interviewSessionRepository,
            InterviewSessionReportRepository reportRepository) {
        this.matchAnalysisRepository = matchAnalysisRepository;
        this.jobRepository = jobRepository;
        this.interviewSessionRepository = interviewSessionRepository;
        this.reportRepository = reportRepository;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(UUID userId) {
        List<MatchAnalysis> matches = matchAnalysisRepository.findByUserIdOrderByCreatedAtDesc(userId);
        List<InterviewSession> sessions = interviewSessionRepository.findByUserIdOrderByStartedAtDesc(userId);

        BigDecimal latestMatchScore = matches.isEmpty() ? null : matches.get(0).getOverallScore();

        List<InterviewSessionReport> completedReports = sessions.stream()
                .filter(s -> "COMPLETED".equals(s.getStatus()))
                .map(s -> reportRepository.findBySessionId(s.getId()).orElse(null))
                .filter(Objects::nonNull)
                .toList();
        BigDecimal averageInterviewScore = completedReports.isEmpty() ? null
                : completedReports.stream().map(InterviewSessionReport::getOverallScore)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(completedReports.size()), 2, RoundingMode.HALF_UP);

        List<String> topSkillGaps = matches.stream()
                .limit(5)
                .flatMap(m -> m.getMissingRequiredSkills().stream())
                .collect(Collectors.groupingBy(s -> s, Collectors.counting()))
                .entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .limit(8)
                .map(Map.Entry::getKey)
                .toList();

        List<DashboardResponse.RecentMatch> recentMatches = matches.stream().limit(5).map(m -> {
            Job job = jobRepository.findById(m.getJobId()).orElse(null);
            return new DashboardResponse.RecentMatch(
                    m.getId(), m.getJobId(), job != null ? job.getTitle() : null,
                    job != null ? job.getCompany() : null, m.getOverallScore(), m.getCreatedAt());
        }).toList();

        List<DashboardResponse.RecentInterview> recentInterviews = sessions.stream().limit(5).map(s -> {
            Job job = jobRepository.findById(s.getJobId()).orElse(null);
            BigDecimal score = reportRepository.findBySessionId(s.getId()).map(InterviewSessionReport::getOverallScore).orElse(null);
            return new DashboardResponse.RecentInterview(
                    s.getId(), job != null ? job.getTitle() : null, s.getStatus(), score, s.getStartedAt());
        }).toList();

        return new DashboardResponse(
                latestMatchScore, jobRepository.findByUserIdOrderByCreatedAtDesc(userId).size(),
                (int) sessions.stream().filter(s -> "COMPLETED".equals(s.getStatus())).count(),
                averageInterviewScore, topSkillGaps, recentMatches, recentInterviews);
    }
}
