package com.careeros.service;

import com.careeros.dto.interview.*;
import com.careeros.entity.*;
import com.careeros.entity.json.TopicScore;
import com.careeros.exception.ApiExceptions.BadRequestException;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.*;
import com.careeros.service.ai.AnswerEvaluation;
import com.careeros.service.ai.InterviewReportSynthesis;
import com.careeros.service.ai.OpenAiClient;
import com.careeros.service.ai.RagRetrievalService;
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

@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);
    private static final List<String> DEFAULT_DIFFICULTY_ORDER = List.of("EASY", "MEDIUM", "HARD");
    private static final Map<String, String> SKILL_TOPIC_KEYWORDS = Map.ofEntries(
            Map.entry("java", "JAVA"), Map.entry("spring", "SPRING_BOOT"), Map.entry("spring boot", "SPRING_BOOT"),
            Map.entry("react", "REACT"), Map.entry("javascript", "REACT"), Map.entry("typescript", "REACT"),
            Map.entry("sql", "SQL"), Map.entry("postgres", "SQL"), Map.entry("postgresql", "SQL"),
            Map.entry("mysql", "SQL"), Map.entry("database", "DBMS")
    );
    private static final List<String> FALLBACK_TOPIC_POOL = List.of(
            "DSA", "CS_FUNDAMENTALS", "SYSTEM_DESIGN", "OOP", "DBMS", "OPERATING_SYSTEMS",
            "COMPUTER_NETWORKS", "BEHAVIORAL");

    private final InterviewSessionRepository sessionRepository;
    private final InterviewQuestionRepository questionRepository;
    private final InterviewAnswerRepository answerRepository;
    private final InterviewFeedbackRepository feedbackRepository;
    private final InterviewSessionReportRepository reportRepository;
    private final JobRepository jobRepository;
    private final JobSkillRepository jobSkillRepository;
    private final SkillRepository skillRepository;
    private final ResumeRepository resumeRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final KnowledgeChunkRepository knowledgeChunkRepository;
    private final RagRetrievalService ragRetrievalService;
    private final OpenAiClient openAiClient;
    private final ObjectMapper objectMapper;

    public InterviewService(
            InterviewSessionRepository sessionRepository,
            InterviewQuestionRepository questionRepository,
            InterviewAnswerRepository answerRepository,
            InterviewFeedbackRepository feedbackRepository,
            InterviewSessionReportRepository reportRepository,
            JobRepository jobRepository,
            JobSkillRepository jobSkillRepository,
            SkillRepository skillRepository,
            ResumeRepository resumeRepository,
            CandidateProfileRepository candidateProfileRepository,
            KnowledgeChunkRepository knowledgeChunkRepository,
            RagRetrievalService ragRetrievalService,
            OpenAiClient openAiClient,
            ObjectMapper objectMapper) {
        this.sessionRepository = sessionRepository;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.feedbackRepository = feedbackRepository;
        this.reportRepository = reportRepository;
        this.jobRepository = jobRepository;
        this.jobSkillRepository = jobSkillRepository;
        this.skillRepository = skillRepository;
        this.resumeRepository = resumeRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.knowledgeChunkRepository = knowledgeChunkRepository;
        this.ragRetrievalService = ragRetrievalService;
        this.openAiClient = openAiClient;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public InterviewSessionResponse startInterview(UUID userId, StartInterviewRequest request) {
        Job job = jobRepository.findByIdAndUserId(request.jobId(), userId)
                .orElseThrow(() -> new NotFoundException("Job not found"));
        Resume resume = resumeRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)
                .orElseThrow(() -> new BadRequestException("Upload or paste a resume before starting an interview"));

        int maxQuestions = request.maxQuestions() != null
                ? Math.max(3, Math.min(15, request.maxQuestions())) : 8;

        List<String> topicRotation = buildTopicRotation(job.getId());
        String firstTopic = topicRotation.get(0);

        InterviewSession session = InterviewSession.builder()
                .userId(userId)
                .jobId(job.getId())
                .resumeId(resume.getId())
                .status("IN_PROGRESS")
                .currentDifficulty("MEDIUM")
                .currentTopic(firstTopic)
                .maxQuestions(maxQuestions)
                .build();
        session = sessionRepository.save(session);

        InterviewQuestion firstQuestion = askQuestion(session, job, firstTopic, "MEDIUM", 1);

        return toSessionResponse(session, job, toQuestionResponse(firstQuestion));
    }

    private InterviewQuestion askQuestion(InterviewSession session, Job job, String topic, String difficulty, int sequenceNumber) {
        String queryText = "Interview question about " + topic + " at " + difficulty
                + " difficulty for a " + (job.getTitle() != null ? job.getTitle() : "software engineering") + " role.";
        // Exclude questions already asked in this session: otherwise a candidate who keeps
        // struggling on one topic/difficulty would be served the same question again.
        List<UUID> alreadyAsked = questionRepository.findBySessionIdOrderBySequenceNumberAsc(session.getId()).stream()
                .map(InterviewQuestion::getKnowledgeChunkId)
                .filter(Objects::nonNull)
                .toList();
        VectorStore.RetrievedChunk chunk = ragRetrievalService.retrieveNextQuestion(
                queryText, topic, difficulty, null, alreadyAsked);

        String questionText;
        UUID chunkId = null;
        String resolvedTopic = topic;
        String resolvedType = "TECHNICAL";
        if (chunk != null) {
            questionText = chunk.content();
            chunkId = chunk.id();
            resolvedTopic = chunk.topic();
            resolvedType = chunk.questionType();
        } else {
            questionText = "Tell me about a challenging technical problem you solved recently related to " + topic + ".";
        }

        InterviewQuestion question = InterviewQuestion.builder()
                .sessionId(session.getId())
                .knowledgeChunkId(chunkId)
                .sequenceNumber(sequenceNumber)
                .questionText(questionText)
                .topic(resolvedTopic)
                .difficulty(difficulty)
                .questionType(resolvedType)
                .build();
        return questionRepository.save(question);
    }

    private List<String> buildTopicRotation(UUID jobId) {
        LinkedHashSet<String> topics = new LinkedHashSet<>();
        List<JobSkill> jobSkills = jobSkillRepository.findByJobId(jobId);
        Map<UUID, String> skillNames = SkillNames.byId(skillRepository,
                jobSkills.stream().map(JobSkill::getSkillId).toList());
        for (JobSkill js : jobSkills) {
            String skillName = skillNames.getOrDefault(js.getSkillId(), "");
            String normalized = skillName.toLowerCase(Locale.ROOT);
            for (var entry : SKILL_TOPIC_KEYWORDS.entrySet()) {
                if (normalized.contains(entry.getKey())) {
                    topics.add(entry.getValue());
                }
            }
        }
        topics.addAll(FALLBACK_TOPIC_POOL);
        return new ArrayList<>(topics);
    }

    @Transactional
    public AnswerFeedbackResponse submitAnswer(UUID userId, UUID sessionId, UUID questionId, SubmitAnswerRequest request) {
        InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new NotFoundException("Interview session not found"));
        if (!"IN_PROGRESS".equals(session.getStatus())) {
            throw new BadRequestException("This interview session has already ended");
        }
        InterviewQuestion question = questionRepository.findByIdAndSessionId(questionId, sessionId)
                .orElseThrow(() -> new NotFoundException("Question not found in this session"));
        if (answerRepository.findByQuestionId(questionId).isPresent()) {
            throw new BadRequestException("This question has already been answered");
        }

        InterviewAnswer answer = answerRepository.save(InterviewAnswer.builder()
                .questionId(questionId)
                .answerText(request.answerText())
                .build());

        AnswerEvaluation evaluation = evaluateAnswer(question, request.answerText());
        InterviewFeedback feedback = feedbackRepository.save(InterviewFeedback.builder()
                .answerId(answer.getId())
                .correctnessScore(clampScore(evaluation.correctnessScore()))
                .technicalDepthScore(clampScore(evaluation.technicalDepthScore()))
                .clarityScore(clampScore(evaluation.clarityScore()))
                .completenessScore(clampScore(evaluation.completenessScore()))
                .missingConcepts(evaluation.missingConcepts() == null ? List.of() : evaluation.missingConcepts())
                .feedbackText(evaluation.feedbackText())
                .build());

        long answeredCount = questionRepository.countBySessionId(sessionId);
        boolean sessionCompleted = answeredCount >= session.getMaxQuestions();

        InterviewQuestionResponse nextQuestionResponse = null;
        if (!sessionCompleted) {
            String nextDifficulty = adaptDifficulty(session.getCurrentDifficulty(), feedback.getCorrectnessScore());
            String nextTopic = adaptTopic(session, feedback.getCorrectnessScore());
            session.setCurrentDifficulty(nextDifficulty);
            session.setCurrentTopic(nextTopic);
            sessionRepository.save(session);

            Job job = jobRepository.findById(session.getJobId()).orElse(null);
            InterviewQuestion nextQuestion = askQuestion(
                    session, job, nextTopic, nextDifficulty, (int) answeredCount + 1);
            nextQuestionResponse = toQuestionResponse(nextQuestion);
        } else {
            session.setStatus("COMPLETED");
            session.setCompletedAt(java.time.Instant.now());
            sessionRepository.save(session);
            generateReport(session);
        }

        return new AnswerFeedbackResponse(
                feedback.getCorrectnessScore(), feedback.getTechnicalDepthScore(),
                feedback.getClarityScore(), feedback.getCompletenessScore(),
                feedback.getMissingConcepts(), feedback.getFeedbackText(),
                sessionCompleted, nextQuestionResponse);
    }

    private String adaptDifficulty(String current, BigDecimal correctness) {
        int idx = DEFAULT_DIFFICULTY_ORDER.indexOf(current);
        if (idx < 0) idx = 1;
        if (correctness.compareTo(BigDecimal.valueOf(75)) >= 0) {
            idx = Math.min(idx + 1, DEFAULT_DIFFICULTY_ORDER.size() - 1);
        } else if (correctness.compareTo(BigDecimal.valueOf(45)) < 0) {
            idx = Math.max(idx - 1, 0);
        }
        return DEFAULT_DIFFICULTY_ORDER.get(idx);
    }

    private String adaptTopic(InterviewSession session, BigDecimal correctness) {
        // Struggled badly: stay on the same topic for a follow-up question.
        if (correctness.compareTo(BigDecimal.valueOf(45)) < 0) {
            return session.getCurrentTopic();
        }
        List<String> rotation = buildTopicRotation(session.getJobId());
        int idx = rotation.indexOf(session.getCurrentTopic());
        return rotation.get((idx + 1) % rotation.size());
    }

    private AnswerEvaluation evaluateAnswer(InterviewQuestion question, String answerText) {
        String system = """
                You are a rigorous but fair technical interviewer evaluating one candidate answer.
                Score each dimension from 0 to 100. Be grounded and specific — reference concrete gaps.
                Do not reveal a full model answer; give concise, actionable feedback (2-4 sentences).
                Respond as a single JSON object:
                {
                  "correctnessScore": 0,
                  "technicalDepthScore": 0,
                  "clarityScore": 0,
                  "completenessScore": 0,
                  "missingConcepts": [""],
                  "feedbackText": ""
                }
                """;
        String idealAnswerNotes = question.getKnowledgeChunkId() != null
                ? knowledgeChunkRepository.findById(question.getKnowledgeChunkId())
                        .map(KnowledgeChunk::getIdealAnswerNotes).orElse(null)
                : null;
        String user = """
                Question (%s, %s difficulty): %s
                %s
                Candidate's answer: %s
                """.formatted(
                question.getTopic(), question.getDifficulty(), question.getQuestionText(),
                idealAnswerNotes != null && !idealAnswerNotes.isBlank()
                        ? "Grading notes (for your reference only, do not quote verbatim): " + idealAnswerNotes
                        : "",
                answerText);
        try {
            String responseJson = openAiClient.chatJson(system, user, 0.2);
            return objectMapper.readValue(responseJson, AnswerEvaluation.class);
        } catch (Exception e) {
            log.error("Answer evaluation failed for question {}", question.getId(), e);
            return new AnswerEvaluation(
                    BigDecimal.valueOf(50), BigDecimal.valueOf(50), BigDecimal.valueOf(50), BigDecimal.valueOf(50),
                    List.of(), "We couldn't fully evaluate this answer due to an AI provider issue; a neutral score was recorded.");
        }
    }

    private static BigDecimal clampScore(BigDecimal score) {
        if (score == null) return BigDecimal.valueOf(50);
        return score.max(BigDecimal.ZERO).min(BigDecimal.valueOf(100));
    }

    @Transactional
    public InterviewReportResponse generateReport(InterviewSession session) {
        List<InterviewQuestion> questions = questionRepository.findBySessionIdOrderBySequenceNumberAsc(session.getId());
        List<UUID> answerIds = new ArrayList<>();
        Map<UUID, InterviewAnswer> answersByQuestion = new HashMap<>();
        for (InterviewQuestion q : questions) {
            answerRepository.findByQuestionId(q.getId()).ifPresent(a -> {
                answersByQuestion.put(q.getId(), a);
                answerIds.add(a.getId());
            });
        }
        List<InterviewFeedback> feedbacks = feedbackRepository.findByAnswerIdIn(answerIds);
        Map<UUID, InterviewFeedback> feedbackByAnswer = feedbacks.stream()
                .collect(Collectors.toMap(InterviewFeedback::getAnswerId, f -> f));

        List<QuestionAnswerFeedbackDto> qaList = new ArrayList<>();
        Map<String, List<BigDecimal>> topicScores = new LinkedHashMap<>();
        List<BigDecimal> correctness = new ArrayList<>();
        List<BigDecimal> clarity = new ArrayList<>();
        List<BigDecimal> depth = new ArrayList<>();
        List<BigDecimal> completeness = new ArrayList<>();

        for (InterviewQuestion q : questions) {
            InterviewAnswer a = answersByQuestion.get(q.getId());
            if (a == null) continue;
            InterviewFeedback f = feedbackByAnswer.get(a.getId());
            if (f == null) continue;
            qaList.add(new QuestionAnswerFeedbackDto(
                    q.getSequenceNumber(), q.getQuestionText(), q.getTopic(), q.getDifficulty(),
                    a.getAnswerText(), f.getCorrectnessScore(), f.getFeedbackText()));
            topicScores.computeIfAbsent(q.getTopic(), k -> new ArrayList<>()).add(f.getCorrectnessScore());
            correctness.add(f.getCorrectnessScore());
            clarity.add(f.getClarityScore());
            depth.add(f.getTechnicalDepthScore());
            completeness.add(f.getCompletenessScore());
        }

        BigDecimal technicalScore = average(concat(correctness, depth));
        BigDecimal communicationScore = average(clarity);
        BigDecimal problemSolvingScore = average(completeness);
        BigDecimal overallScore = average(List.of(technicalScore, communicationScore, problemSolvingScore));

        List<TopicScore> topicBreakdown = topicScores.entrySet().stream()
                .map(e -> TopicScore.builder()
                        .topic(e.getKey())
                        .score(average(e.getValue()).doubleValue())
                        .questionsCount(e.getValue().size())
                        .build())
                .toList();

        InterviewReportSynthesis synthesis = synthesizeReport(qaList, topicBreakdown, overallScore);

        InterviewSessionReport report = InterviewSessionReport.builder()
                .sessionId(session.getId())
                .overallScore(overallScore)
                .technicalScore(technicalScore)
                .communicationScore(communicationScore)
                .problemSolvingScore(problemSolvingScore)
                .topicBreakdown(topicBreakdown)
                .strengths(synthesis.strengths() == null ? List.of() : synthesis.strengths())
                .weaknesses(synthesis.weaknesses() == null ? List.of() : synthesis.weaknesses())
                .recommendedTopics(synthesis.recommendedTopics() == null ? List.of() : synthesis.recommendedTopics())
                .preparationPlan(synthesis.preparationPlan() == null ? List.of() : synthesis.preparationPlan())
                .build();
        report = reportRepository.save(report);

        return new InterviewReportResponse(
                session.getId(), report.getOverallScore(), report.getTechnicalScore(),
                report.getCommunicationScore(), report.getProblemSolvingScore(), report.getTopicBreakdown(),
                report.getStrengths(), report.getWeaknesses(), report.getRecommendedTopics(),
                report.getPreparationPlan(), qaList);
    }

    private InterviewReportSynthesis synthesizeReport(
            List<QuestionAnswerFeedbackDto> qaList, List<TopicScore> topicBreakdown, BigDecimal overallScore) {
        String system = """
                You are synthesizing a final interview performance report from per-question feedback that has
                already been scored. Do not re-score anything — summarize patterns across the data given.
                Respond as a single JSON object:
                {"strengths": [""], "weaknesses": [""], "recommendedTopics": [""], "preparationPlan": [""]}
                strengths/weaknesses: 2-5 short bullet points grounded in the topic scores and feedback text.
                recommendedTopics: topics to study next, ordered by priority.
                preparationPlan: 3-6 concrete next steps (e.g. "Practice X problems on Y", "Rebuild Z with tests").
                """;
        StringBuilder user = new StringBuilder("Overall score: " + overallScore + "/100\n\nTopic breakdown:\n");
        topicBreakdown.forEach(t -> user.append(String.format("- %s: %.1f/100 (%d questions)%n", t.getTopic(), t.getScore(), t.getQuestionsCount())));
        user.append("\nPer-question feedback:\n");
        qaList.forEach(qa -> user.append(String.format("Q%d [%s/%s]: %s%n  Feedback: %s%n",
                qa.sequenceNumber(), qa.topic(), qa.difficulty(), qa.questionText(), qa.feedbackText())));

        try {
            String responseJson = openAiClient.chatJson(system, user.toString(), 0.3);
            return objectMapper.readValue(responseJson, InterviewReportSynthesis.class);
        } catch (Exception e) {
            log.warn("Report synthesis failed, returning topic-only breakdown: {}", e.getMessage());
            return new InterviewReportSynthesis(List.of(), List.of(), List.of(), List.of());
        }
    }

    private static BigDecimal average(List<BigDecimal> values) {
        if (values == null || values.isEmpty()) return BigDecimal.ZERO;
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }

    private static List<BigDecimal> concat(List<BigDecimal> a, List<BigDecimal> b) {
        List<BigDecimal> result = new ArrayList<>(a);
        result.addAll(b);
        return result;
    }

    @Transactional(readOnly = true)
    public InterviewSessionResponse getSession(UUID userId, UUID sessionId) {
        InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new NotFoundException("Interview session not found"));
        Job job = jobRepository.findById(session.getJobId()).orElse(null);
        InterviewQuestionResponse currentQuestion = null;
        if ("IN_PROGRESS".equals(session.getStatus())) {
            InterviewQuestion latest = questionRepository.findFirstBySessionIdOrderBySequenceNumberDesc(sessionId).orElse(null);
            if (latest != null && answerRepository.findByQuestionId(latest.getId()).isEmpty()) {
                currentQuestion = toQuestionResponse(latest);
            }
        }
        return toSessionResponse(session, job, currentQuestion);
    }

    @Transactional(readOnly = true)
    public List<InterviewSessionResponse> listSessions(UUID userId) {
        List<InterviewSession> sessions = sessionRepository.findByUserIdOrderByStartedAtDesc(userId);
        if (sessions.isEmpty()) {
            return List.of();
        }
        // One query each for the jobs, questions and answers of every session, not a few per session.
        Map<UUID, Job> jobs = jobRepository.findAllById(sessions.stream().map(InterviewSession::getJobId)
                .collect(Collectors.toSet())).stream().collect(Collectors.toMap(Job::getId, j -> j));
        Map<UUID, List<InterviewQuestion>> questionsBySession = questionRepository
                .findBySessionIdIn(sessions.stream().map(InterviewSession::getId).toList()).stream()
                .collect(Collectors.groupingBy(InterviewQuestion::getSessionId));
        Map<UUID, InterviewQuestion> latestQuestions = new HashMap<>();
        sessions.stream().filter(s -> "IN_PROGRESS".equals(s.getStatus())).forEach(s ->
                questionsBySession.getOrDefault(s.getId(), List.of()).stream()
                        .max(Comparator.comparing(InterviewQuestion::getSequenceNumber))
                        .ifPresent(latest -> latestQuestions.put(s.getId(), latest)));
        Set<UUID> answered = latestQuestions.isEmpty() ? Set.of()
                : answerRepository.findByQuestionIdIn(latestQuestions.values().stream().map(InterviewQuestion::getId).toList())
                        .stream().map(InterviewAnswer::getQuestionId).collect(Collectors.toSet());

        return sessions.stream().map(s -> {
            InterviewQuestion latest = latestQuestions.get(s.getId());
            InterviewQuestionResponse current = latest == null || answered.contains(latest.getId())
                    ? null : toQuestionResponse(latest);
            return toSessionResponse(s, jobs.get(s.getJobId()), current,
                    questionsBySession.getOrDefault(s.getId(), List.of()).size());
        }).toList();
    }

    @Transactional(readOnly = true)
    public InterviewReportResponse getReport(UUID userId, UUID sessionId) {
        InterviewSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new NotFoundException("Interview session not found"));
        if (!"COMPLETED".equals(session.getStatus())) {
            throw new BadRequestException("This interview is not completed yet");
        }
        InterviewSessionReport report = reportRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new NotFoundException("Report not found for this session"));
        List<InterviewQuestion> questions = questionRepository.findBySessionIdOrderBySequenceNumberAsc(sessionId);
        List<QuestionAnswerFeedbackDto> qaList = new ArrayList<>();
        for (InterviewQuestion q : questions) {
            InterviewAnswer a = answerRepository.findByQuestionId(q.getId()).orElse(null);
            if (a == null) continue;
            InterviewFeedback f = feedbackRepository.findByAnswerId(a.getId()).orElse(null);
            if (f == null) continue;
            qaList.add(new QuestionAnswerFeedbackDto(
                    q.getSequenceNumber(), q.getQuestionText(), q.getTopic(), q.getDifficulty(),
                    a.getAnswerText(), f.getCorrectnessScore(), f.getFeedbackText()));
        }
        return new InterviewReportResponse(
                sessionId, report.getOverallScore(), report.getTechnicalScore(), report.getCommunicationScore(),
                report.getProblemSolvingScore(), report.getTopicBreakdown(), report.getStrengths(),
                report.getWeaknesses(), report.getRecommendedTopics(), report.getPreparationPlan(), qaList);
    }

    private InterviewQuestionResponse toQuestionResponse(InterviewQuestion q) {
        return new InterviewQuestionResponse(
                q.getId(), q.getSequenceNumber(), q.getQuestionText(), q.getTopic(),
                q.getDifficulty(), q.getQuestionType(), q.getAskedAt());
    }

    private InterviewSessionResponse toSessionResponse(InterviewSession session, Job job, InterviewQuestionResponse currentQuestion) {
        return toSessionResponse(session, job, currentQuestion, questionRepository.countBySessionId(session.getId()));
    }

    /** {@code asked} counts the questions asked so far, including the current one. */
    private InterviewSessionResponse toSessionResponse(
            InterviewSession session, Job job, InterviewQuestionResponse currentQuestion, long asked) {
        return new InterviewSessionResponse(
                session.getId(), session.getJobId(), job != null ? job.getTitle() : null, session.getStatus(),
                session.getCurrentDifficulty(), session.getCurrentTopic(), session.getMaxQuestions(),
                (int) asked, session.getStartedAt(), session.getCompletedAt(), currentQuestion);
    }
}
