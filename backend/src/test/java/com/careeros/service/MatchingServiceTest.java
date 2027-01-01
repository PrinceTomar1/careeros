package com.careeros.service;

import com.careeros.dto.match.MatchAnalysisResponse;
import com.careeros.entity.CandidateProfile;
import com.careeros.entity.CandidateSkill;
import com.careeros.entity.Job;
import com.careeros.entity.JobSkill;
import com.careeros.entity.MatchAnalysis;
import com.careeros.entity.Resume;
import com.careeros.entity.Skill;
import com.careeros.exception.ApiExceptions.BadRequestException;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.CandidateProfileRepository;
import com.careeros.repository.CandidateSkillRepository;
import com.careeros.repository.JobRepository;
import com.careeros.repository.JobSkillRepository;
import com.careeros.repository.MatchAnalysisRepository;
import com.careeros.repository.ResumeRepository;
import com.careeros.repository.SkillRepository;
import com.careeros.service.ai.OpenAiClient;
import com.careeros.service.ai.VectorStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the match-scoring formula:
 * overall = 0.35 * semantic + 0.35 * required + 0.15 * preferred + 0.15 * experience.
 */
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
    final UUID kafka = UUID.randomUUID();
    final UUID react = UUID.randomUUID();

    final List<JobSkill> jobSkills = new ArrayList<>();
    final List<CandidateSkill> candidateSkills = new ArrayList<>();
    Job job;
    CandidateProfile profile;

    @BeforeEach
    void setUp() throws Exception {
        service = new MatchingService(resumeRepository, candidateProfileRepository, candidateSkillRepository,
                jobRepository, jobSkillRepository, skillRepository, matchAnalysisRepository, vectorStore,
                openAiClient, new ObjectMapper());

        job = Job.builder().id(jobId).userId(userId).title("Backend Engineer").company("Acme").build();
        profile = CandidateProfile.builder().id(profileId).resumeId(resumeId).userId(userId)
                .totalExperienceYears(BigDecimal.valueOf(3)).build();

        when(resumeRepository.findByIdAndUserId(resumeId, userId))
                .thenReturn(Optional.of(Resume.builder().id(resumeId).userId(userId).build()));
        when(jobRepository.findByIdAndUserId(jobId, userId)).thenReturn(Optional.of(job));
        when(candidateProfileRepository.findByResumeId(resumeId)).thenReturn(Optional.of(profile));
        when(candidateSkillRepository.findByCandidateProfileId(profileId)).thenReturn(candidateSkills);
        when(jobSkillRepository.findByJobId(jobId)).thenReturn(jobSkills);
        when(skillRepository.findAllById(any())).thenAnswer(inv -> {
            Iterable<UUID> ids = inv.getArgument(0);
            List<Skill> found = new java.util.ArrayList<>();
            for (UUID id : ids) {
                String name = id.equals(java) ? "Java" : id.equals(kafka) ? "Kafka" : id.equals(react) ? "React" : null;
                if (name != null) {
                    found.add(Skill.builder().id(id).name(name).build());
                }
            }
            return found;
        });
        when(matchAnalysisRepository.save(any(MatchAnalysis.class))).thenAnswer(inv -> {
            MatchAnalysis a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });
        when(openAiClient.chatJson(anyString(), anyString(), anyDouble()))
                .thenReturn("{\"explanation\":\"Solid Java fit.\",\"recommendations\":[\"Learn Kafka\"]}");
    }

    private void jobNeeds(UUID skill, String importance) {
        jobSkills.add(JobSkill.builder().id(UUID.randomUUID()).jobId(jobId).skillId(skill).importance(importance).build());
    }

    private void candidateHas(UUID skill) {
        candidateSkills.add(CandidateSkill.builder().id(UUID.randomUUID()).candidateProfileId(profileId).skillId(skill).build());
    }

    @Test
    void combinesAllFourComponentsWithTheDocumentedWeights() {
        jobNeeds(java, "REQUIRED");
        jobNeeds(kafka, "REQUIRED");
        jobNeeds(react, "PREFERRED");
        candidateHas(java);
        candidateHas(react);
        job.setMinExperienceYears(BigDecimal.valueOf(6)); // candidate has 3 -> 50%
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(0.8);

        MatchAnalysisResponse result = service.analyze(userId, resumeId, jobId);

        assertThat(result.semanticSimilarityScore()).isEqualByComparingTo("80");
        assertThat(result.requiredSkillScore()).isEqualByComparingTo("50");
        assertThat(result.preferredSkillScore()).isEqualByComparingTo("100");
        assertThat(result.experienceScore()).isEqualByComparingTo("50");
        // 0.35*80 + 0.35*50 + 0.15*100 + 0.15*50 = 28 + 17.5 + 15 + 7.5
        assertThat(result.overallScore()).isEqualByComparingTo("68.00");
        assertThat(result.matchingSkills()).containsExactlyInAnyOrder("Java", "React");
        assertThat(result.missingRequiredSkills()).containsExactly("Kafka");
        assertThat(result.missingPreferredSkills()).isEmpty();
        assertThat(result.experienceGapNotes()).hasSize(1);
        assertThat(result.explanation()).isEqualTo("Solid Java fit.");
        assertThat(result.recommendations()).containsExactly("Learn Kafka");
        assertThat(result.jobTitle()).isEqualTo("Backend Engineer");
    }

    @Test
    void jobWithNoListedSkillsOrExperienceDoesNotPenaliseTheCandidate() {
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(0.6);

        MatchAnalysisResponse result = service.analyze(userId, resumeId, jobId);

        assertThat(result.requiredSkillScore()).isEqualByComparingTo("100");
        assertThat(result.preferredSkillScore()).isEqualByComparingTo("100");
        assertThat(result.experienceScore()).isEqualByComparingTo("100");
        assertThat(result.experienceGapNotes()).isEmpty();
    }

    @Test
    void missingEmbeddingFallsBackToANeutralSemanticScore() {
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(null);

        MatchAnalysisResponse result = service.analyze(userId, resumeId, jobId);

        assertThat(result.semanticSimilarityScore()).isEqualByComparingTo("50");
    }

    @Test
    void similarityOutsideZeroToOneIsClamped() {
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(-0.3);
        assertThat(service.analyze(userId, resumeId, jobId).semanticSimilarityScore()).isEqualByComparingTo("0");

        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(1.2);
        assertThat(service.analyze(userId, resumeId, jobId).semanticSimilarityScore()).isEqualByComparingTo("100");
    }

    @Test
    void candidateWithMoreThanTheMinimumExperienceGetsFullExperienceScore() {
        job.setMinExperienceYears(BigDecimal.valueOf(2));
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(0.5);

        MatchAnalysisResponse result = service.analyze(userId, resumeId, jobId);

        assertThat(result.experienceScore()).isEqualByComparingTo("100");
        assertThat(result.experienceGapNotes()).isEmpty();
    }

    @Test
    void llmFailureStillSavesTheMatchWithADataOnlyExplanation() {
        jobNeeds(java, "REQUIRED");
        candidateHas(java);
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(0.9);
        when(openAiClient.chatJson(anyString(), anyString(), anyDouble())).thenThrow(new RuntimeException("429 quota"));

        MatchAnalysisResponse result = service.analyze(userId, resumeId, jobId);

        assertThat(result.explanation()).startsWith("Overall match score is " + result.overallScore());
        assertThat(result.recommendations()).isEmpty();
        verify(matchAnalysisRepository).save(any(MatchAnalysis.class));
    }

    @Test
    void persistsExactlyWhatItReturns() {
        jobNeeds(java, "REQUIRED");
        when(vectorStore.cosineSimilarity(profileId, jobId)).thenReturn(0.7);

        MatchAnalysisResponse result = service.analyze(userId, resumeId, jobId);

        ArgumentCaptor<MatchAnalysis> saved = ArgumentCaptor.forClass(MatchAnalysis.class);
        verify(matchAnalysisRepository).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(userId);
        assertThat(saved.getValue().getOverallScore()).isEqualByComparingTo(result.overallScore());
        assertThat(saved.getValue().getMissingRequiredSkills()).containsExactly("Java");
    }

    @Test
    void resumeOwnedBySomeoneElseIsNotFound() {
        when(resumeRepository.findByIdAndUserId(resumeId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.analyze(userId, resumeId, jobId))
                .isInstanceOf(NotFoundException.class).hasMessageContaining("Resume");
        verify(matchAnalysisRepository, never()).save(any());
    }

    @Test
    void jobOwnedBySomeoneElseIsNotFound() {
        when(jobRepository.findByIdAndUserId(jobId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.analyze(userId, resumeId, jobId))
                .isInstanceOf(NotFoundException.class).hasMessageContaining("Job");
    }

    @Test
    void resumeThatHasNotFinishedParsingIsRejected() {
        when(candidateProfileRepository.findByResumeId(resumeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.analyze(userId, resumeId, jobId))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void getByIdIsScopedToTheOwner() {
        UUID matchId = UUID.randomUUID();
        when(matchAnalysisRepository.findByIdAndUserId(matchId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(userId, matchId)).isInstanceOf(NotFoundException.class);
    }
}
