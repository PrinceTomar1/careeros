package com.careeros.service;

import com.careeros.dto.interview.SubmitAnswerRequest;
import com.careeros.entity.InterviewAnswer;
import com.careeros.entity.InterviewQuestion;
import com.careeros.entity.InterviewSession;
import com.careeros.exception.ApiExceptions.BadRequestException;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.*;
import com.careeros.service.ai.OpenAiClient;
import com.careeros.service.ai.RagRetrievalService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewServiceTest {

    @Mock InterviewSessionRepository sessionRepository;
    @Mock InterviewQuestionRepository questionRepository;
    @Mock InterviewAnswerRepository answerRepository;
    @Mock InterviewFeedbackRepository feedbackRepository;
    @Mock InterviewSessionReportRepository reportRepository;
    @Mock JobRepository jobRepository;
    @Mock JobSkillRepository jobSkillRepository;
    @Mock SkillRepository skillRepository;
    @Mock ResumeRepository resumeRepository;
    @Mock CandidateProfileRepository candidateProfileRepository;
    @Mock KnowledgeChunkRepository knowledgeChunkRepository;
    @Mock RagRetrievalService ragRetrievalService;
    @Mock OpenAiClient openAiClient;

    InterviewService service;
    final UUID userId = UUID.randomUUID();
    final UUID sessionId = UUID.randomUUID();
    final UUID questionId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new InterviewService(sessionRepository, questionRepository, answerRepository, feedbackRepository,
                reportRepository, jobRepository, jobSkillRepository, skillRepository, resumeRepository,
                candidateProfileRepository, knowledgeChunkRepository, ragRetrievalService, openAiClient,
                new ObjectMapper());
    }

    @ParameterizedTest(name = "{0} with correctness {1} -> {2}")
    @CsvSource({
            "EASY,   80, MEDIUM",
            "MEDIUM, 75, HARD",
            "HARD,   95, HARD",
            "MEDIUM, 60, MEDIUM",
            "HARD,   44, MEDIUM",
            "EASY,   10, EASY",
            "UNKNOWN, 90, HARD",
    })
    void difficultyAdaptsToAnswerQuality(String current, int correctness, String expected) {
        assertThat(InterviewService.adaptDifficulty(current, BigDecimal.valueOf(correctness))).isEqualTo(expected);
    }

    @Test
    void cannotAnswerInAnotherUsersSession() {
        when(sessionRepository.findByIdAndUserId(sessionId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submitAnswer(userId, sessionId, questionId, new SubmitAnswerRequest("x")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void cannotAnswerAfterSessionEnded() {
        when(sessionRepository.findByIdAndUserId(sessionId, userId)).thenReturn(Optional.of(
                InterviewSession.builder().id(sessionId).userId(userId).status("COMPLETED").build()));

        assertThatThrownBy(() -> service.submitAnswer(userId, sessionId, questionId, new SubmitAnswerRequest("x")))
                .isInstanceOf(BadRequestException.class);
        verify(answerRepository, never()).save(any());
    }

    @Test
    void cannotAnswerSameQuestionTwice() {
        when(sessionRepository.findByIdAndUserId(sessionId, userId)).thenReturn(Optional.of(
                InterviewSession.builder().id(sessionId).userId(userId).status("IN_PROGRESS").build()));
        when(questionRepository.findByIdAndSessionId(questionId, sessionId))
                .thenReturn(Optional.of(InterviewQuestion.builder().id(questionId).sessionId(sessionId).build()));
        when(answerRepository.findByQuestionId(questionId))
                .thenReturn(Optional.of(InterviewAnswer.builder().questionId(questionId).build()));

        assertThatThrownBy(() -> service.submitAnswer(userId, sessionId, questionId, new SubmitAnswerRequest("x")))
                .isInstanceOf(BadRequestException.class);
        verify(answerRepository, never()).save(any());
    }
}
