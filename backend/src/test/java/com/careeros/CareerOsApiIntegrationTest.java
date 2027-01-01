package com.careeros;

import com.careeros.service.ai.OpenAiClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack API test: the real Spring context, security filter chain, Flyway migrations and
 * pgvector queries against a real Postgres, with only the external AI provider replaced by a
 * deterministic fake. Runs in CI against a pgvector service container; locally it runs when
 * CAREEROS_IT_DATABASE_URL points at a Postgres with the vector extension available, e.g.
 * <pre>
 *   CAREEROS_IT_DATABASE_URL=jdbc:postgresql://localhost:5432/careeros_it mvn test
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "CAREEROS_IT_DATABASE_URL", matches = ".+")
class CareerOsApiIntegrationTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("CAREEROS_IT_DATABASE_URL"));
        registry.add("spring.datasource.username", () -> env("CAREEROS_IT_DATABASE_USERNAME", "careeros"));
        registry.add("spring.datasource.password", () -> env("CAREEROS_IT_DATABASE_PASSWORD", "careeros"));
        registry.add("spring.data.redis.host", () -> env("CAREEROS_IT_REDIS_HOST", "localhost"));
        registry.add("spring.data.redis.port", () -> env("CAREEROS_IT_REDIS_PORT", "6379"));
        registry.add("careeros.jwt.secret", () -> "integration-test-secret-long-enough-for-hs512-0123456789abcdefghij");
        registry.add("careeros.ai.api-key", () -> ""); // skip knowledge-base seeding at startup
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean OpenAiClient openAiClient;

    private static final String RESUME_JSON = """
            {"summary": "Backend engineer with 3 years of Java and Spring Boot",
             "education": [], "experience": [], "projects": [], "certifications": [], "achievements": [],
             "totalExperienceYears": 3,
             "skills": [
               {"name": "Java", "category": "LANGUAGE", "proficiency": "ADVANCED", "evidence": "3 years"},
               {"name": "Spring Boot", "category": "FRAMEWORK", "proficiency": "ADVANCED", "evidence": "APIs"},
               {"name": "PostgreSQL", "category": "DATABASE", "proficiency": "INTERMEDIATE", "evidence": "schemas"}
             ]}
            """;

    private static final String JOB_JSON = """
            {"title": "Backend Engineer", "company": "Acme", "minExperienceYears": 2, "maxExperienceYears": 5,
             "educationRequirement": null, "responsibilities": ["Build APIs"], "keywords": ["java"],
             "requiredSkills": [{"name": "Java", "category": "LANGUAGE"}, {"name": "Kafka", "category": "TOOL"}],
             "preferredSkills": [{"name": "PostgreSQL", "category": "DATABASE"}]}
            """;

    @BeforeEach
    void fakeModel() {
        when(openAiClient.chatJson(anyString(), anyString(), anyDouble())).thenAnswer(inv -> {
            String system = inv.getArgument(0);
            if (system.contains("resume parser")) return RESUME_JSON;
            if (system.contains("technical recruiter")) return JOB_JSON;
            if (system.contains("career coach")) return "{\"explanation\":\"Good fit.\",\"recommendations\":[\"Learn Kafka\"]}";
            if (system.contains("evaluating one candidate answer")) {
                return "{\"correctnessScore\":80,\"technicalDepthScore\":70,\"clarityScore\":90,"
                        + "\"completenessScore\":60,\"missingConcepts\":[],\"feedbackText\":\"Nice.\"}";
            }
            if (system.contains("final interview performance report")) {
                return "{\"strengths\":[\"Clear\"],\"weaknesses\":[],\"recommendedTopics\":[],\"preparationPlan\":[\"Practice\"]}";
            }
            throw new IllegalStateException("Unexpected prompt: " + system);
        });
        when(openAiClient.chatWithHistory(anyList(), anyDouble())).thenReturn("Learn Kafka next.");
        when(openAiClient.embed(anyString())).thenAnswer(inv -> bagOfWords(inv.getArgument(0)));
        when(openAiClient.embedBatch(anyList())).thenAnswer(inv -> {
            List<String> texts = inv.getArgument(0);
            List<float[]> out = new ArrayList<>();
            texts.forEach(t -> out.add(bagOfWords(t)));
            return out;
        });
    }

    /** Deterministic 1536-dim embedding: texts sharing words get a positive cosine similarity. */
    private static float[] bagOfWords(String text) {
        float[] v = new float[1536];
        for (String word : text.toLowerCase(Locale.ROOT).split("\\W+")) {
            if (!word.isBlank()) v[Math.floorMod(word.hashCode(), 1536)] += 1f;
        }
        v[0] += 0.01f; // never an all-zero vector
        return v;
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        return mvc.perform(request);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String register(String email) throws Exception {
        return json(call(post("/api/auth/register"), null,
                java.util.Map.of("email", email, "password", "Passw0rd!long", "fullName", "IT User"))
                .andExpect(status().isCreated())).get("token").asText();
    }

    private static String uniqueEmail() {
        return "it-" + UUID.randomUUID() + "@example.com";
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        call(get("/actuator/health"), null, null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        call(get("/api/dashboard"), null, null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        call(get("/api/dashboard"), "not-a-jwt", null).andExpect(status().isUnauthorized());

        // A token signed with someone else's secret must not authenticate.
        String forged = new com.careeros.security.JwtService(
                "attacker-secret-that-is-long-enough-for-hs512-signing-0123456789abcdef", 60)
                .generateToken(UUID.randomUUID(), "evil@example.com");
        call(get("/api/dashboard"), forged, null).andExpect(status().isUnauthorized());
    }

    @Test
    void registrationAndLoginRules() throws Exception {
        String email = uniqueEmail();
        register(email);

        call(post("/api/auth/register"), null,
                java.util.Map.of("email", email.toUpperCase(Locale.ROOT), "password", "Passw0rd!long", "fullName", "Dup"))
                .andExpect(status().isConflict());
        call(post("/api/auth/register"), null,
                java.util.Map.of("email", "not-an-email", "password", "Passw0rd!long", "fullName", "X"))
                .andExpect(status().isBadRequest());
        call(post("/api/auth/register"), null,
                java.util.Map.of("email", uniqueEmail(), "password", "short", "fullName", "X"))
                .andExpect(status().isBadRequest());

        call(post("/api/auth/login"), null, java.util.Map.of("email", email, "password", "wrong-password"))
                .andExpect(status().isUnauthorized());
        String token = json(call(post("/api/auth/login"), null, java.util.Map.of("email", email, "password", "Passw0rd!long"))
                .andExpect(status().isOk())).get("token").asText();
        call(get("/api/dashboard"), token, null).andExpect(status().isOk());
    }

    @Test
    void fullCandidateJourneyFromResumeToInterviewReport() throws Exception {
        String token = register(uniqueEmail());

        JsonNode resume = json(call(post("/api/resumes/paste"), token,
                java.util.Map.of("text", "Jane Doe. Backend engineer. Java, Spring Boot, PostgreSQL. 3 years."))
                .andExpect(status().isCreated()));
        String resumeId = resume.get("id").asText();

        JsonNode job = json(call(post("/api/jobs/analyze"), token, java.util.Map.of(
                "title", "Backend Engineer", "company", "Acme",
                "description", "Backend Engineer with Java and Kafka; PostgreSQL is a plus. 2-5 years."))
                .andExpect(status().isCreated()));
        String jobId = job.get("id").asText();

        JsonNode match = json(call(post("/api/matches/analyze"), token, java.util.Map.of("resumeId", resumeId, "jobId", jobId))
                .andExpect(status().isCreated()));
        assertThat(match.get("requiredSkillScore").decimalValue()).isEqualByComparingTo("50");    // Java yes, Kafka no
        assertThat(match.get("preferredSkillScore").decimalValue()).isEqualByComparingTo("100");  // PostgreSQL
        assertThat(match.get("experienceScore").decimalValue()).isEqualByComparingTo("100");      // 3y >= 2y
        // Both embeddings were stored and compared by pgvector, so this is a real cosine, not the 50 fallback.
        assertThat(match.get("semanticSimilarityScore").decimalValue()).isNotEqualByComparingTo("50");
        assertThat(match.get("missingRequiredSkills").toString()).contains("Kafka");
        call(get("/api/matches/" + match.get("id").asText()), token, null).andExpect(status().isOk());

        // Regression: a second resume and job whose skills ALL already exist in the taxonomy. No new
        // Skill row gets created, so nothing incidentally flushes Hibernate before the raw-JDBC
        // embedding UPDATE — the embeddings must still be stored and compared.
        String resume2 = json(call(post("/api/resumes/paste"), token,
                java.util.Map.of("text", "Second resume. Backend developer: Java, Spring Boot and PostgreSQL, three years of work."))
                .andExpect(status().isCreated())).get("id").asText();
        String job2 = json(call(post("/api/jobs/analyze"), token, java.util.Map.of(
                "title", "Java Engineer", "company", "Beta",
                "description", "Java engineer wanted. Kafka experience required, PostgreSQL is nice to have. 2+ years."))
                .andExpect(status().isCreated())).get("id").asText();
        JsonNode match2 = json(call(post("/api/matches/analyze"), token, java.util.Map.of("resumeId", resume2, "jobId", job2))
                .andExpect(status().isCreated()));
        assertThat(match2.get("semanticSimilarityScore").decimalValue()).isNotEqualByComparingTo("50");

        // Another user cannot read or use this user's data.
        String stranger = register(uniqueEmail());
        call(get("/api/jobs/" + jobId), stranger, null).andExpect(status().isNotFound());
        call(get("/api/matches/" + match.get("id").asText()), stranger, null).andExpect(status().isNotFound());

        JsonNode session = json(call(post("/api/interviews"), token, java.util.Map.of("jobId", jobId, "maxQuestions", 3))
                .andExpect(status().isCreated()));
        String sessionId = session.get("id").asText();
        String questionId = session.get("currentQuestion").get("id").asText();
        call(get("/api/interviews/" + sessionId + "/report"), token, null).andExpect(status().isBadRequest());

        for (int i = 1; i <= 3; i++) {
            JsonNode feedback = json(call(post("/api/interviews/" + sessionId + "/questions/" + questionId + "/answer"), token,
                    java.util.Map.of("answerText", "A thoughtful answer number " + i))
                    .andExpect(status().isOk()));
            assertThat(feedback.get("sessionCompleted").asBoolean()).isEqualTo(i == 3);
            if (i < 3) questionId = feedback.get("nextQuestion").get("id").asText();
        }

        JsonNode report = json(call(get("/api/interviews/" + sessionId + "/report"), token, null).andExpect(status().isOk()));
        assertThat(report.get("questions")).hasSize(3);
        assertThat(report.get("communicationScore").decimalValue()).isEqualByComparingTo("90");
        assertThat(report.get("strengths").toString()).contains("Clear");

        call(post("/api/chat"), token, java.util.Map.of("message", "What should I learn next?", "history", List.of()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value("Learn Kafka next."));

        call(get("/api/dashboard"), token, null).andExpect(status().isOk());
    }

    @Test
    void aSkillIsStoredOncePerJobAndResumeHoweverItIsSpelled() throws Exception {
        String repeatedSkills = """
                {"title": "Java Engineer", "company": "Acme", "responsibilities": [], "keywords": [],
                 "requiredSkills": [{"name": "Java 17+", "category": "LANGUAGE"}, {"name": "Java", "category": "LANGUAGE"},
                                    {"name": "Kafka", "category": "TOOL"}],
                 "preferredSkills": [{"name": "Kafka", "category": "TOOL"}, {"name": "PostgreSQL", "category": "DATABASE"}]}
                """;
        // doReturn, not when(...): when() would call the mock, whose fakeModel() answer rejects it.
        org.mockito.Mockito.doReturn(repeatedSkills).when(openAiClient)
                .chatJson(org.mockito.ArgumentMatchers.contains("technical recruiter"), anyString(), anyDouble());
        String token = register(uniqueEmail());
        JsonNode resume = json(call(post("/api/resumes/paste"), token,
                java.util.Map.of("text", "Jane Doe. Backend engineer. Java, Spring Boot, PostgreSQL. 3 years."))
                .andExpect(status().isCreated()));
        JsonNode job = json(call(post("/api/jobs/analyze"), token, java.util.Map.of(
                "title", "Java Engineer", "company", "Acme",
                "description", "Java 17+ and Kafka required; Kafka and PostgreSQL a plus. " + UUID.randomUUID()))
                .andExpect(status().isCreated()));
        assertThat(job.get("skills")).hasSize(3);

        JsonNode match = json(call(post("/api/matches/analyze"), token,
                java.util.Map.of("resumeId", resume.get("id").asText(), "jobId", job.get("id").asText()))
                .andExpect(status().isCreated()));
        assertThat(match.get("requiredSkillScore").decimalValue()).isEqualByComparingTo("50"); // Java yes, Kafka no

        // Saving a profile with the skills it already has, one of them twice, used to fail with a 500.
        List<JsonNode> skills = new ArrayList<>();
        resume.get("skills").forEach(skills::add);
        skills.add(resume.get("skills").get(0));
        JsonNode updated = json(call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/resumes/" + resume.get("id").asText()), token, java.util.Map.of("skills", skills))
                .andExpect(status().isOk()));
        assertThat(updated.get("skills")).hasSize(3);
    }
}
