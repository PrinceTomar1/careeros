package com.careeros.service;

import com.careeros.dto.match.MatchAnalysisResponse;
import com.careeros.entity.*;
import com.careeros.exception.ApiExceptions.BadRequestException;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.*;
import com.careeros.service.ai.MatchExplanation;
import com.careeros.service.ai.OpenAiClient;
import com.careeros.service.ai.VectorStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;
import java.util.Map;

@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);

    private final ResumeRepository resumeRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final CandidateSkillRepository candidateSkillRepository;
    private final JobRepository jobRepository;
    private final JobSkillRepository jobSkillRepository;
    private final SkillRepository skillRepository;
    private final MatchAnalysisRepository matchAnalysisRepository;
    private final VectorStore vectorStore;
    private final OpenAiClient openAiClient;
    private final ObjectMapper objectMapper;

    public MatchingService(
            ResumeRepository resumeRepository,
            CandidateProfileRepository candidateProfileRepository,
            CandidateSkillRepository candidateSkillRepository,
            JobRepository jobRepository,
            JobSkillRepository jobSkillRepository,
            SkillRepository skillRepository,
            MatchAnalysisRepository matchAnalysisRepository,
            VectorStore vectorStore,
            OpenAiClient openAiClient,
            ObjectMapper objectMapper) {
        this.resumeRepository = resumeRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.candidateSkillRepository = candidateSkillRepository;
        this.jobRepository = jobRepository;
        this.jobSkillRepository = jobSkillRepository;
        this.skillRepository = skillRepository;
        this.matchAnalysisRepository = matchAnalysisRepository;
        this.vectorStore = vectorStore;
        this.openAiClient = openAiClient;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public MatchAnalysisResponse analyze(UUID userId, UUID resumeId, UUID jobId) {
        Resume resume = resumeRepository.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new NotFoundException("Resume not found"));
        Job job = jobRepository.findByIdAndUserId(jobId, userId)
                .orElseThrow(() -> new NotFoundException("Job not found"));
        CandidateProfile profile = candidateProfileRepository.findByResumeId(resumeId)
                .orElseThrow(() -> new BadRequestException("This resume has not finished parsing yet"));

        Set<UUID> candidateSkillIds = candidateSkillRepository.findByCandidateProfileId(profile.getId()).stream()
                .map(CandidateSkill::getSkillId).collect(Collectors.toSet());

        List<JobSkill> jobSkills = jobSkillRepository.findByJobId(jobId);
        List<JobSkill> requiredJobSkills = jobSkills.stream()
                .filter(js -> "REQUIRED".equals(js.getImportance())).toList();
        List<JobSkill> preferredJobSkills = jobSkills.stream()
                .filter(js -> "PREFERRED".equals(js.getImportance())).toList();
        Map<UUID, String> skillNames = SkillNames.byId(skillRepository,
                jobSkills.stream().map(JobSkill::getSkillId).toList());

        List<String> matchingSkills = new ArrayList<>();
        List<String> missingRequired = new ArrayList<>();
        List<String> missingPreferred = new ArrayList<>();

        int requiredMatched = 0;
        for (JobSkill js : requiredJobSkills) {
            String name = skillNames.getOrDefault(js.getSkillId(), "Unknown");
            if (candidateSkillIds.contains(js.getSkillId())) {
                requiredMatched++;
                matchingSkills.add(name);
            } else {
                missingRequired.add(name);
            }
        }
        int preferredMatched = 0;
        for (JobSkill js : preferredJobSkills) {
            String name = skillNames.getOrDefault(js.getSkillId(), "Unknown");
            if (candidateSkillIds.contains(js.getSkillId())) {
                preferredMatched++;
                matchingSkills.add(name);
            } else {
                missingPreferred.add(name);
            }
        }

        BigDecimal requiredSkillScore = requiredJobSkills.isEmpty()
                ? BigDecimal.valueOf(100)
                : percentage(requiredMatched, requiredJobSkills.size());
        BigDecimal preferredSkillScore = preferredJobSkills.isEmpty()
                ? BigDecimal.valueOf(100)
                : percentage(preferredMatched, preferredJobSkills.size());

        Double similarity = vectorStore.cosineSimilarity(profile.getId(), jobId);
        BigDecimal semanticSimilarityScore = similarity == null
                ? BigDecimal.valueOf(50)
                : BigDecimal.valueOf(Math.max(0, Math.min(1, similarity)) * 100).setScale(2, RoundingMode.HALF_UP);

        List<String> experienceGapNotes = new ArrayList<>();
        BigDecimal experienceScore = computeExperienceScore(profile, job, experienceGapNotes);

        BigDecimal overallScore = semanticSimilarityScore.multiply(BigDecimal.valueOf(0.35))
                .add(requiredSkillScore.multiply(BigDecimal.valueOf(0.35)))
                .add(preferredSkillScore.multiply(BigDecimal.valueOf(0.15)))
                .add(experienceScore.multiply(BigDecimal.valueOf(0.15)))
                .setScale(2, RoundingMode.HALF_UP);

        MatchExplanation explanation = generateExplanation(
                job, matchingSkills, missingRequired, missingPreferred, experienceGapNotes, overallScore);

        MatchAnalysis analysis = MatchAnalysis.builder()
                .userId(userId)
                .resumeId(resumeId)
                .jobId(jobId)
                .overallScore(overallScore)
                .semanticSimilarityScore(semanticSimilarityScore)
                .requiredSkillScore(requiredSkillScore)
                .preferredSkillScore(preferredSkillScore)
                .experienceScore(experienceScore)
                .matchingSkills(matchingSkills)
                .missingRequiredSkills(missingRequired)
                .missingPreferredSkills(missingPreferred)
                .experienceGapNotes(experienceGapNotes)
                .recommendations(explanation.recommendations() == null ? List.of() : explanation.recommendations())
                .explanation(explanation.explanation())
                .build();
        analysis = matchAnalysisRepository.save(analysis);

        return toResponse(analysis, job);
    }

    private BigDecimal computeExperienceScore(CandidateProfile profile, Job job, List<String> gapNotes) {
        if (job.getMinExperienceYears() == null || job.getMinExperienceYears().compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.valueOf(100);
        }
        BigDecimal candidateYears = profile.getTotalExperienceYears() == null ? BigDecimal.ZERO : profile.getTotalExperienceYears();
        BigDecimal minYears = job.getMinExperienceYears();
        if (candidateYears.compareTo(minYears) >= 0) {
            return BigDecimal.valueOf(100);
        }
        gapNotes.add(String.format(
                "This role expects at least %.1f years of experience; the resume shows approximately %.1f years",
                minYears.doubleValue(), candidateYears.doubleValue()));
        if (minYears.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.valueOf(100);
        BigDecimal ratio = candidateYears.divide(minYears, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
        return ratio.min(BigDecimal.valueOf(100)).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private MatchExplanation generateExplanation(
            Job job, List<String> matching, List<String> missingRequired,
            List<String> missingPreferred, List<String> experienceGaps, BigDecimal overallScore) {
        String system = """
                You are a career coach explaining a resume-to-job match to a candidate. You are given the
                ALREADY-COMPUTED match data below — do not invent a different score or additional skills.
                Write a short, honest 2-4 sentence explanation of why the candidate matches or doesn't match,
                grounded strictly in the data given, plus 3-5 concrete, actionable recommendations (things to
                learn, build, or highlight). Respond as a single JSON object: {"explanation": "", "recommendations": [""]}
                """;
        String user = """
                Job title: %s
                Overall match score: %s / 100
                Matching skills: %s
                Missing required skills: %s
                Missing preferred skills: %s
                Experience gaps: %s
                """.formatted(
                job.getTitle(), overallScore,
                String.join(", ", matching.isEmpty() ? List.of("none") : matching),
                String.join(", ", missingRequired.isEmpty() ? List.of("none") : missingRequired),
                String.join(", ", missingPreferred.isEmpty() ? List.of("none") : missingPreferred),
                String.join("; ", experienceGaps.isEmpty() ? List.of("none") : experienceGaps));

        try {
            String responseJson = openAiClient.chatJson(system, user, 0.3);
            return objectMapper.readValue(responseJson, MatchExplanation.class);
        } catch (Exception e) {
            log.warn("Match explanation generation failed, falling back to a data-only summary: {}", e.getMessage());
            String fallback = "Overall match score is " + overallScore + "/100 based on skill overlap, "
                    + "experience alignment, and semantic similarity between the resume and job description.";
            return new MatchExplanation(fallback, List.of());
        }
    }

    private static BigDecimal percentage(int matched, int total) {
        return BigDecimal.valueOf(matched).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional(readOnly = true)
    public MatchAnalysisResponse getById(UUID userId, UUID matchId) {
        MatchAnalysis analysis = matchAnalysisRepository.findByIdAndUserId(matchId, userId)
                .orElseThrow(() -> new NotFoundException("Match analysis not found"));
        Job job = jobRepository.findByIdAndUserId(analysis.getJobId(), userId).orElse(null);
        return toResponse(analysis, job);
    }

    @Transactional(readOnly = true)
    public List<MatchAnalysisResponse> listForUser(UUID userId) {
        List<MatchAnalysis> analyses = matchAnalysisRepository.findByUserIdOrderByCreatedAtDesc(userId);
        // One query for every match's job, not one per match.
        Map<UUID, Job> jobs = jobRepository.findAllById(analyses.stream().map(MatchAnalysis::getJobId)
                        .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Job::getId, j -> j));
        return analyses.stream()
                .map(a -> toResponse(a, jobs.get(a.getJobId())))
                .toList();
    }

    private MatchAnalysisResponse toResponse(MatchAnalysis a, Job job) {
        return new MatchAnalysisResponse(
                a.getId(), a.getResumeId(), a.getJobId(),
                job != null ? job.getTitle() : null, job != null ? job.getCompany() : null,
                a.getOverallScore(), a.getSemanticSimilarityScore(), a.getRequiredSkillScore(),
                a.getPreferredSkillScore(), a.getExperienceScore(), a.getMatchingSkills(),
                a.getMissingRequiredSkills(), a.getMissingPreferredSkills(), a.getExperienceGapNotes(),
                a.getRecommendations(), a.getExplanation(), a.getCreatedAt());
    }
}
