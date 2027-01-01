package com.careeros.service;

import com.careeros.dto.interview.AnswerFeedbackResponse;
import com.careeros.dto.interview.InterviewReportResponse;
import com.careeros.dto.interview.InterviewSessionResponse;
import com.careeros.dto.interview.StartInterviewRequest;
import com.careeros.dto.interview.SubmitAnswerRequest;
import com.careeros.entity.InterviewAnswer;
import com.careeros.entity.InterviewFeedback;
import com.careeros.entity.InterviewQuestion;
import com.careeros.entity.InterviewSession;
import com.careeros.entity.InterviewSessionReport;
import com.careeros.entity.Job;
import com.careeros.entity.JobSkill;
import com.careeros.entity.Resume;
import com.careeros.entity.Skill;
import com.careeros.entity.json.TopicScore;
import com.careeros.exception.ApiExceptions.BadRequestException;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.CandidateProfileRepository;
import com.careeros.repository.InterviewAnswerRepository;
import com.careeros.repository.InterviewFeedbackRepository;
import com.careeros.repository.InterviewQuestionRepository;
import com.careeros.repository.InterviewSessionReportRepository;
import com.careeros.repository.InterviewSessionRepository;
import com.careeros.repository.JobRepository;
import com.careeros.repository.JobSkillRepository;
import com.careeros.repository.KnowledgeChunkRepository;
import com.careeros.repository.ResumeRepository;
import com.careeros.repository.SkillRepository;
import com.careeros.service.ai.OpenAiClient;
import com.careeros.service.ai.RagRetrievalService;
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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Exercises the adaptive interview loop against in-memory fakes of the repositories, so the
 * difficulty/topic adaptation, score clamping, AI-failure fallback and final report maths are
 * all checked without a database or a real model.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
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
    final UUID jobId = UUID.randomUUID();
    final UUID javaSkill = UUID.randomUUID();

    final Map<UUID, InterviewSession> sessions = new HashMap<>();
    final List<InterviewQuestion> questions = new ArrayList<>();
    final Map<UUID, InterviewAnswer> answersByQuestion = new HashMap<>();
    final List<InterviewFeedback> feedbacks = new ArrayList<>();
    final Map<UUID, InterviewSessionReport> reports = new HashMap<>();
    /** Queue of JSON payloads the fake model returns for answer evaluations, in order. */
    final Deque<String> evaluations = new ArrayDeque<>();
    boolean knowledgeBaseEmpty = false;

    @BeforeEach
    void setUp() {
        service = new InterviewService(sessionRepository, questionRepository, answerRepository, feedbackRepository,
                reportRepository, jobRepository, jobSkillRepository, skillRepository, resumeRepository,
                candidateProfileRepository, knowledgeChunkRepository, ragRetrievalService, openAiClient,
                new ObjectMapper());

        Job job = Job.builder().id(jobId).userId(userId).title("Java Developer").build();
        when(jobRepository.findByIdAndUserId(jobId, userId)).thenReturn(Optional.of(job));
        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(resumeRepository.findFirstByUserIdOrderByCreatedAtDesc(userId))
                .thenReturn(Optional.of(Resume.builder().id(UUID.randomUUID()).userId(userId).build()));
        when(jobSkillRepository.findByJobId(jobId)).thenReturn(List.of(
                JobSkill.builder().jobId(jobId).skillId(javaSkill).importance("REQUIRED").build()));
        when(skillRepository.findAllById(any())).thenReturn(List.of(Skill.builder().id(javaSkill).name("Java").build()));

        // Sessions
        when(sessionRepository.save(any(InterviewSession.class))).thenAnswer(inv -> {
            InterviewSession s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            sessions.put(s.getId(), s);
            return s;
        });
        when(sessionRepository.findByIdAndUserId(any(), eq(userId)))
                .thenAnswer(inv -> Optional.ofNullable(sessions.get(inv.<UUID>getArgument(0))));

        // Questions
        when(questionRepository.save(any(InterviewQuestion.class))).thenAnswer(inv -> {
            InterviewQuestion q = inv.getArgument(0);
            q.setId(UUID.randomUUID());
            questions.add(q);
            return q;
        });
        when(questionRepository.countBySessionId(any())).thenAnswer(inv ->
                questions.stream().filter(q -> q.getSessionId().equals(inv.getArgument(0))).count());
        when(questionRepository.findByIdAndSessionId(any(), any())).thenAnswer(inv -> questions.stream()
                .filter(q -> q.getId().equals(inv.getArgument(0)) && q.getSessionId().equals(inv.getArgument(1)))
                .findFirst());
        when(questionRepository.findBySessionIdOrderBySequenceNumberAsc(any())).thenAnswer(inv -> questions.stream()
                .filter(q -> q.getSessionId().equals(inv.getArgument(0))).toList());
        when(questionRepository.findFirstBySessionIdOrderBySequenceNumberDesc(any())).thenAnswer(inv -> questions.stream()
                .filter(q -> q.getSessionId().equals(inv.getArgument(0)))
                .max(java.util.Comparator.comparing(InterviewQuestion::getSequenceNumber)));

        // Answers + feedback
        when(answerRepository.save(any(InterviewAnswer.class))).thenAnswer(inv -> {
            InterviewAnswer a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            answersByQuestion.put(a.getQuestionId(), a);
            return a;
        });
        when(answerRepository.findByQuestionId(any()))
                .thenAnswer(inv -> Optional.ofNullable(answersByQuestion.get(inv.<UUID>getArgument(0))));
        when(feedbackRepository.save(any(InterviewFeedback.class))).thenAnswer(inv -> {
            InterviewFeedback f = inv.getArgument(0);
            f.setId(UUID.randomUUID());
            feedbacks.add(f);
            return f;
        });
        when(feedbackRepository.findByAnswerIdIn(anyList())).thenAnswer(inv -> {
            List<UUID> ids = inv.getArgument(0);
            return feedbacks.stream().filter(f -> ids.contains(f.getAnswerId())).toList();
        });
        when(feedbackRepository.findByAnswerId(any())).thenAnswer(inv -> feedbacks.stream()
                .filter(f -> f.getAnswerId().equals(inv.getArgument(0))).findFirst());
        when(reportRepository.save(any(InterviewSessionReport.class))).thenAnswer(inv -> {
            InterviewSessionReport r = inv.getArgument(0);
            reports.put(r.getSessionId(), r);
            return r;
        });
        when(reportRepository.findBySessionId(any()))
                .thenAnswer(inv -> Optional.ofNullable(reports.get(inv.<UUID>getArgument(0))));

        // Knowledge base: return a question on whatever topic/difficulty was asked for.
        when(ragRetrievalService.retrieveNextQuestion(anyString(), anyString(), anyString(), isNull(), anyList()))
                .thenAnswer(inv -> knowledgeBaseEmpty ? null : new VectorStore.RetrievedChunk(
                        UUID.randomUUID(), "KB question on " + inv.getArgument(1), inv.getArgument(1),
                        inv.getArgument(2), "java", "TECHNICAL", null, 0.9));

        // Model: evaluations come from the queue; report synthesis gets a fixed answer.
        when(openAiClient.chatJson(anyString(), anyString(), anyDouble())).thenAnswer(inv -> {
            String system = inv.getArgument(0);
            if (system.contains("synthesizing a final interview performance report")) {
                return "{\"strengths\":[\"Java internals\"],\"weaknesses\":[\"CS fundamentals\"],"
                        + "\"recommendedTopics\":[\"CS_FUNDAMENTALS\"],\"preparationPlan\":[\"Revise OS basics\"]}";
            }
            String next = evaluations.poll();
            if (next == null) throw new IllegalStateException("model unavailable");
            return next;
        });
    }

    private static String eval(int correctness, int depth, int clarity, int completeness) {
        return """
                {"correctnessScore": %d, "technicalDepthScore": %d, "clarityScore": %d,
                 "completenessScore": %d, "missingConcepts": ["x"], "feedbackText": "fb"}
                """.formatted(correctness, depth, clarity, completeness);
    }

    private InterviewSessionResponse start(Integer maxQuestions) {
        return service.startInterview(userId, new StartInterviewRequest(jobId, maxQuestions));
    }

    private AnswerFeedbackResponse answerCurrent(UUID sessionId) {
        UUID questionId = service.getSession(userId, sessionId).currentQuestion().id();
        return service.submitAnswer(userId, sessionId, questionId, new SubmitAnswerRequest("my answer"));
    }

    @Test
    void maxQuestionsIsClampedBetweenThreeAndFifteenAndDefaultsToEight() {
        assertThat(start(1).maxQuestions()).isEqualTo(3);
        assertThat(start(99).maxQuestions()).isEqualTo(15);
        assertThat(start(null).maxQuestions()).isEqualTo(8);
        assertThat(start(5).maxQuestions()).isEqualTo(5);
    }

    @Test
    void firstQuestionIsOnATopicDerivedFromTheJobsSkillsAtMediumDifficulty() {
        InterviewSessionResponse session = start(3);

        assertThat(session.status()).isEqualTo("IN_PROGRESS");
        assertThat(session.currentTopic()).isEqualTo("JAVA");
        assertThat(session.currentQuestion().difficulty()).isEqualTo("MEDIUM");
        assertThat(session.currentQuestion().questionText()).isEqualTo("KB question on JAVA");
        assertThat(session.questionsAsked()).isEqualTo(1);
    }

    @Test
    void cannotStartWithoutAResume() {
        when(resumeRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> start(3)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void cannotStartOnSomeoneElsesJob() {
        when(jobRepository.findByIdAndUserId(jobId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> start(3)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void emptyKnowledgeBaseFallsBackToAGeneratedBehaviouralPrompt() {
        knowledgeBaseEmpty = true;

        InterviewSessionResponse session = start(3);

        assertThat(session.currentQuestion().questionText()).contains("challenging technical problem").contains("JAVA");
    }

    @Test
    void strongAnswerRaisesDifficultyAndMovesToTheNextTopic() {
        UUID sessionId = start(5).id();
        evaluations.add(eval(85, 80, 80, 80));

        AnswerFeedbackResponse feedback = answerCurrent(sessionId);

        assertThat(feedback.sessionCompleted()).isFalse();
        assertThat(feedback.nextQuestion().difficulty()).isEqualTo("HARD");
        assertThat(feedback.nextQuestion().topic()).isEqualTo("DSA");
        assertThat(feedback.nextQuestion().sequenceNumber()).isEqualTo(2);
    }

    @Test
    void weakAnswerLowersDifficultyAndStaysOnTheSameTopic() {
        UUID sessionId = start(5).id();
        evaluations.add(eval(20, 20, 40, 10));

        AnswerFeedbackResponse feedback = answerCurrent(sessionId);

        assertThat(feedback.nextQuestion().difficulty()).isEqualTo("EASY");
        assertThat(feedback.nextQuestion().topic()).isEqualTo("JAVA");
    }

    @Test
    void neverAsksTheSameKnowledgeBaseQuestionTwiceInOneSession() {
        UUID sessionId = start(5).id();
        evaluations.add(eval(10, 10, 10, 10)); // weak answer: same topic again, so a repeat was likely
        evaluations.add(eval(10, 10, 10, 10));

        answerCurrent(sessionId);
        answerCurrent(sessionId);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> excluded = ArgumentCaptor.forClass(List.class);
        verify(ragRetrievalService, times(3))
                .retrieveNextQuestion(anyString(), anyString(), anyString(), isNull(), excluded.capture());
        List<UUID> askedChunkIds = questions.stream().map(InterviewQuestion::getKnowledgeChunkId).toList();
        assertThat(excluded.getAllValues().get(0)).isEmpty();
        assertThat(excluded.getAllValues().get(1)).containsExactly(askedChunkIds.get(0));
        assertThat(excluded.getAllValues().get(2)).containsExactly(askedChunkIds.get(0), askedChunkIds.get(1));
    }

    @Test
    void middlingAnswerKeepsDifficultyButMovesTopic() {
        UUID sessionId = start(5).id();
        evaluations.add(eval(60, 60, 60, 60));

        AnswerFeedbackResponse feedback = answerCurrent(sessionId);

        assertThat(feedback.nextQuestion().difficulty()).isEqualTo("MEDIUM");
        assertThat(feedback.nextQuestion().topic()).isEqualTo("DSA");
    }

    @Test
    void outOfRangeModelScoresAreClampedToZeroToHundred() {
        UUID sessionId = start(5).id();
        evaluations.add(eval(150, -10, 100, 0));

        AnswerFeedbackResponse feedback = answerCurrent(sessionId);

        assertThat(feedback.correctnessScore()).isEqualByComparingTo("100");
        assertThat(feedback.technicalDepthScore()).isEqualByComparingTo("0");
    }

    @Test
    void modelFailureRecordsANeutralScoreInsteadOfFailingTheRequest() {
        UUID sessionId = start(5).id();
        // evaluations queue left empty -> fake model throws

        AnswerFeedbackResponse feedback = answerCurrent(sessionId);

        assertThat(feedback.correctnessScore()).isEqualByComparingTo("50");
        assertThat(feedback.clarityScore()).isEqualByComparingTo("50");
        assertThat(feedback.feedbackText()).contains("AI provider issue");
        assertThat(feedback.nextQuestion()).isNotNull();
    }

    @Test
    void sameQuestionCannotBeAnsweredTwice() {
        UUID sessionId = start(5).id();
        UUID firstQuestion = service.getSession(userId, sessionId).currentQuestion().id();
        evaluations.add(eval(60, 60, 60, 60));
        service.submitAnswer(userId, sessionId, firstQuestion, new SubmitAnswerRequest("first"));

        assertThatThrownBy(() -> service.submitAnswer(userId, sessionId, firstQuestion, new SubmitAnswerRequest("again")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("already been answered");
    }

    @Test
    void fullInterviewCompletesAndProducesAReportWithCorrectAverages() {
        UUID sessionId = start(3).id();
        evaluations.add(eval(90, 70, 80, 60)); // JAVA @ MEDIUM -> HARD, next topic DSA
        evaluations.add(eval(60, 40, 50, 30)); // DSA  @ HARD   -> stays HARD, next topic CS_FUNDAMENTALS
        evaluations.add(eval(30, 10, 20, 0));  // CS_FUNDAMENTALS @ HARD

        assertThat(answerCurrent(sessionId).sessionCompleted()).isFalse();
        assertThat(answerCurrent(sessionId).sessionCompleted()).isFalse();
        AnswerFeedbackResponse last = answerCurrent(sessionId);

        assertThat(last.sessionCompleted()).isTrue();
        assertThat(last.nextQuestion()).isNull();
        assertThat(sessions.get(sessionId).getStatus()).isEqualTo("COMPLETED");
        assertThat(sessions.get(sessionId).getCompletedAt()).isNotNull();

        InterviewReportResponse report = service.getReport(userId, sessionId);
        // technical = avg(correctness ∪ depth) = (90+60+30+70+40+10)/6
        assertThat(report.technicalScore()).isEqualByComparingTo("50.00");
        assertThat(report.communicationScore()).isEqualByComparingTo("50.00");   // clarity (80+50+20)/3
        assertThat(report.problemSolvingScore()).isEqualByComparingTo("30.00");  // completeness (60+30+0)/3
        assertThat(report.overallScore()).isEqualByComparingTo("43.33");
        assertThat(report.topicBreakdown()).extracting(TopicScore::getTopic)
                .containsExactly("JAVA", "DSA", "CS_FUNDAMENTALS");
        assertThat(report.topicBreakdown()).extracting(TopicScore::getScore).containsExactly(90.0, 60.0, 30.0);
        assertThat(report.questions()).hasSize(3);
        assertThat(report.strengths()).containsExactly("Java internals");
        assertThat(report.preparationPlan()).containsExactly("Revise OS basics");
    }

    @Test
    void answeringAfterTheSessionEndedIsRejected() {
        UUID sessionId = start(3).id();
        for (int i = 0; i < 3; i++) {
            evaluations.add(eval(60, 60, 60, 60));
            answerCurrent(sessionId);
        }
        UUID anyQuestion = questions.get(0).getId();

        assertThatThrownBy(() -> service.submitAnswer(userId, sessionId, anyQuestion, new SubmitAnswerRequest("late")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("already ended");
    }

    @Test
    void reportIsUnavailableUntilTheInterviewIsCompleted() {
        UUID sessionId = start(3).id();

        assertThatThrownBy(() -> service.getReport(userId, sessionId))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("not completed");
    }

    @Test
    void anotherUsersSessionIsNotFound() {
        UUID sessionId = start(3).id();
        UUID stranger = UUID.randomUUID();
        when(sessionRepository.findByIdAndUserId(sessionId, stranger)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSession(stranger, sessionId)).isInstanceOf(NotFoundException.class);
    }

    /** The list is built in four queries however many interviews there are, and says the same as getSession. */
    @Test
    void listingInterviewsCostsAFixedNumberOfQueries() {
        InterviewSession waiting = InterviewSession.builder().id(UUID.randomUUID()).userId(userId).jobId(jobId).status("IN_PROGRESS").maxQuestions(8).build();
        InterviewSession betweenQuestions = InterviewSession.builder().id(UUID.randomUUID()).userId(userId).jobId(jobId).status("IN_PROGRESS").maxQuestions(8).build();
        InterviewSession finished = InterviewSession.builder().id(UUID.randomUUID()).userId(userId).jobId(jobId).status("COMPLETED").maxQuestions(1).build();
        InterviewQuestion first = listed(waiting, 1);
        InterviewQuestion second = listed(waiting, 2);
        InterviewQuestion justAnswered = listed(betweenQuestions, 1);
        InterviewQuestion only = listed(finished, 1);
        when(sessionRepository.findByUserIdOrderByStartedAtDesc(userId)).thenReturn(List.of(waiting, betweenQuestions, finished));
        when(jobRepository.findAllById(any())).thenReturn(List.of(Job.builder().id(jobId).userId(userId).title("Backend Engineer").build()));
        when(questionRepository.findBySessionIdIn(any())).thenReturn(List.of(second, first, justAnswered, only));
        when(answerRepository.findByQuestionIdIn(any())).thenReturn(List.of(InterviewAnswer.builder().questionId(justAnswered.getId()).build()));

        List<InterviewSessionResponse> sessions = service.listSessions(userId);

        assertThat(sessions).extracting(InterviewSessionResponse::id).containsExactly(waiting.getId(), betweenQuestions.getId(), finished.getId());
        assertThat(sessions).extracting(InterviewSessionResponse::questionsAsked).containsExactly(2, 1, 1);
        assertThat(sessions).extracting(InterviewSessionResponse::jobTitle).containsOnly("Backend Engineer");
        assertThat(sessions.get(0).currentQuestion().id()).isEqualTo(second.getId());
        assertThat(sessions.get(1).currentQuestion()).isNull();
        assertThat(sessions.get(2).currentQuestion()).isNull();
        verify(questionRepository, times(1)).findBySessionIdIn(any());
        verify(answerRepository, times(1)).findByQuestionIdIn(any());
        verify(questionRepository, times(0)).countBySessionId(any());
    }

    private static InterviewQuestion listed(InterviewSession session, int number) {
        return InterviewQuestion.builder().id(UUID.randomUUID()).sessionId(session.getId()).sequenceNumber(number).questionText("Q" + number).build();
    }
}
