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
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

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

        // The jobs and reports of the recent items in one query each, not one per item.
        List<MatchAnalysis> recentMatchList = matches.stream().limit(5).toList();
        List<InterviewSession> recentSessionList = sessions.stream().limit(5).toList();
        Set<UUID> recentJobIds = new HashSet<>();
        recentMatchList.forEach(m -> recentJobIds.add(m.getJobId()));
        recentSessionList.forEach(s -> recentJobIds.add(s.getJobId()));
        Map<UUID, Job> jobsById = recentJobIds.isEmpty() ? Map.of()
                : jobRepository.findAllById(recentJobIds).stream().collect(Collectors.toMap(Job::getId, j -> j));
        Map<UUID, BigDecimal> scoreBySession = recentSessionList.isEmpty() ? Map.of()
                : reportRepository.findBySessionIdIn(recentSessionList.stream().map(InterviewSession::getId).toList())
                        .stream()
                        .filter(r -> r.getOverallScore() != null)
                        .collect(Collectors.toMap(InterviewSessionReport::getSessionId,
                                InterviewSessionReport::getOverallScore, (first, second) -> first));

        List<DashboardResponse.RecentMatch> recentMatches = recentMatchList.stream().map(m -> {
            Job job = jobsById.get(m.getJobId());
            return new DashboardResponse.RecentMatch(
                    m.getId(), m.getJobId(), job != null ? job.getTitle() : null,
                    job != null ? job.getCompany() : null, m.getOverallScore(), m.getCreatedAt());
        }).toList();

        List<DashboardResponse.RecentInterview> recentInterviews = recentSessionList.stream().map(s -> {
            Job job = jobsById.get(s.getJobId());
            BigDecimal score = scoreBySession.get(s.getId());
            return new DashboardResponse.RecentInterview(
                    s.getId(), job != null ? job.getTitle() : null, s.getStatus(), score, s.getStartedAt());
        }).toList();

        return new DashboardResponse(
                latestMatchScore, (int) jobRepository.countByUserId(userId),
                (int) sessions.stream().filter(s -> "COMPLETED".equals(s.getStatus())).count(),
                averageInterviewScore, topSkillGaps, recentMatches, recentInterviews);
    }
}
