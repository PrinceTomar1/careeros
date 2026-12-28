package com.careeros.service;

import com.careeros.dto.match.MatchAnalysisResponse;
import com.careeros.entity.*;
import com.careeros.exception.ApiExceptions.BadRequestException;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.*;
import com.careeros.service.ai.OpenAiClient;
import com.careeros.service.ai.VectorStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MatchingServiceTest {

    @Mock ResumeRepository resumeRepository;
    @Mock CandidateProfileRepository candidateProfileRepository;
    @Mock CandidateSkillRepository candidateSkillRepository;
    @Mock JobRepository jobRepository;
    @Mock JobSkillRepository jobSkillRepository;
    @Mock SkillRepository skillRepository;
    @Mock MatchAnalysisRepository matchAnalysisRepository;
    @Mock VectorStore vectorStore;
    @Mock OpenAiClient openAiClient;

    MatchingService service;

    final UUID userId = UUID.randomUUID();
    final UUID resumeId = UUID.randomUUID();
    final UUID jobId = UUID.randomUUID();
    final UUID profileId = UUID.randomUUID();
    final UUID java = UUID.randomUUID();
    final UUID spring = UUID.randomUUID();
    final UUID kafka = UUID.randomUUID();
    final UUID docker = UUID.randomUUID();

    Job job;
    CandidateProfile profile;

    @BeforeEach
    void setUp() throws Exception {
        service = new MatchingService(resumeRepository, candidateProfileRepository, candidateSkillRepository,
                jobRepository, jobSkillRepository, skillRepository, matchAnalysisRepository,
                vectorStore, openAiClient, new ObjectMapper());

        job = Job.builder().id(jobId).userId(userId).title("Backend Engineer").company("Acme").build();
        profile = CandidateProfile.builder().id(profileId).resumeId(resumeId).userId(userId).build();

        when(resumeRepository.findByIdAndUserId(resumeId, userId))
                .thenReturn(Optional.of(Resume.builder().id(resumeId).userId(userId).build()));
        when(jobRepository.findByIdAndUserId(jobId, userId)).thenReturn(Optional.of(job));
        when(candidateProfileRepository.findByResumeId(resumeId)).thenReturn(Optional.of(profile));
        when(matchAnalysisRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(openAiClient.chatJson(anyString(), anyString(), anyDouble()))
                .thenReturn("{\"explanation\":\"Solid match.\",\"recommendations\":[\"Learn Kafka\"]}");

        Map<UUID, String> names = Map.of(java, "Java", spring, "Spring Boot", kafka, "Kafka", docker, "Docker");
        when(skillRepository.findById(any())).thenAnswer(inv ->
                Optional.ofNullable(names.get((UUID) inv.getArgument(0)))
                        .map(n -> Skill.builder().name(n).build()));
    }

    private void candidateHas(UUID... skillIds) {
        when(candidateSkillRepository.findByCandidateProfileId(profileId)).thenReturn(
                Arrays.stream(skillIds).map(id -> CandidateSkill.builder().skillId(id).build()).toList());
    }

    private void jobNeeds(Map<UUID, String> importanceBySkill) {
        when(jobSkillRepository.findByJobId(jobId)).thenReturn(importanceBySkill.entrySet().stream()
                .map(e -> JobSkill.builder().jobId(jobId).skillId(e.getKey()).importance(e.getValue()).build())
                .toList());
    }

    @Test
    void computesWeightedScoreFromSkillOverlapSimilarityAndExperience() {
        candidateHas(java, docker);
        jobNeeds(Map.of(java, "REQUIRED", spring, "REQUIRED", docker, "PREFERRED", kafka, "PREFERRED"));
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(0.8);

        MatchAnalysisResponse r = service.analyze(userId, resumeId, jobId);

        // required 1/2 = 50, preferred 1/2 = 50, semantic 80, experience 100 (no minimum)
        assertThat(r.requiredSkillScore()).isEqualByComparingTo("50");
        assertThat(r.preferredSkillScore()).isEqualByComparingTo("50");
        assertThat(r.semanticSimilarityScore()).isEqualByComparingTo("80");
        assertThat(r.experienceScore()).isEqualByComparingTo("100");
        // 0.35*80 + 0.35*50 + 0.15*50 + 0.15*100 = 68
        assertThat(r.overallScore()).isEqualByComparingTo("68");
        assertThat(r.matchingSkills()).containsExactlyInAnyOrder("Java", "Docker");
        assertThat(r.missingRequiredSkills()).containsExactly("Spring Boot");
        assertThat(r.missingPreferredSkills()).containsExactly("Kafka");
        assertThat(r.explanation()).isEqualTo("Solid match.");
        assertThat(r.recommendations()).containsExactly("Learn Kafka");
    }

    @Test
    void jobWithNoListedSkillsScoresSkillsAsFullMatch() {
        candidateHas(java);
        jobNeeds(Map.of());
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(1.0);

        MatchAnalysisResponse r = service.analyze(userId, resumeId, jobId);

        assertThat(r.requiredSkillScore()).isEqualByComparingTo("100");
        assertThat(r.preferredSkillScore()).isEqualByComparingTo("100");
        assertThat(r.overallScore()).isEqualByComparingTo("100");
    }

    @Test
    void missingEmbeddingFallsBackToNeutralSimilarityAndSimilarityIsClamped() {
        candidateHas();
        jobNeeds(Map.of());

        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(null);
        assertThat(service.analyze(userId, resumeId, jobId).semanticSimilarityScore()).isEqualByComparingTo("50");

        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(-0.4);
        assertThat(service.analyze(userId, resumeId, jobId).semanticSimilarityScore()).isEqualByComparingTo("0");
    }

    @Test
    void experienceShortfallIsProportionalAndExplained() {
        candidateHas();
        jobNeeds(Map.of());
        job.setMinExperienceYears(BigDecimal.valueOf(4));
        profile.setTotalExperienceYears(BigDecimal.valueOf(1));

        MatchAnalysisResponse r = service.analyze(userId, resumeId, jobId);

        assertThat(r.experienceScore()).isEqualByComparingTo("25");
        assertThat(r.experienceGapNotes()).singleElement().asString().contains("4.0 years");
    }

    @Test
    void meetingExperienceRequirementScoresFull() {
        candidateHas();
        jobNeeds(Map.of());
        job.setMinExperienceYears(BigDecimal.valueOf(2));
        profile.setTotalExperienceYears(BigDecimal.valueOf(3));

        MatchAnalysisResponse r = service.analyze(userId, resumeId, jobId);

        assertThat(r.experienceScore()).isEqualByComparingTo("100");
        assertThat(r.experienceGapNotes()).isEmpty();
    }

    @Test
    void aiFailureStillReturnsScoreWithFallbackExplanation() {
        candidateHas(java);
        jobNeeds(Map.of(java, "REQUIRED"));
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(0.5);
        when(openAiClient.chatJson(anyString(), anyString(), anyDouble())).thenThrow(new RuntimeException("rate limited"));

        MatchAnalysisResponse r = service.analyze(userId, resumeId, jobId);

        assertThat(r.overallScore()).isNotNull();
        assertThat(r.explanation()).contains(r.overallScore().toPlainString());
        assertThat(r.recommendations()).isEmpty();
        verify(matchAnalysisRepository).save(any());
    }

    @Test
    void rejectsResumeThatHasNotFinishedParsing() {
        when(candidateProfileRepository.findByResumeId(resumeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.analyze(userId, resumeId, jobId)).isInstanceOf(BadRequestException.class);
        verify(matchAnalysisRepository, never()).save(any());
    }

    @Test
    void cannotMatchAgainstAnotherUsersJob() {
        when(jobRepository.findByIdAndUserId(jobId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.analyze(userId, resumeId, jobId)).isInstanceOf(NotFoundException.class);
    }
}
