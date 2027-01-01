package com.careeros.service;

import com.careeros.dto.job.AnalyzeJobRequest;
import com.careeros.dto.job.JobResponse;
import com.careeros.dto.job.JobSkillDto;
import com.careeros.entity.Job;
import com.careeros.entity.JobRequirement;
import com.careeros.entity.JobSkill;
import com.careeros.entity.Skill;
import com.careeros.exception.ApiExceptions.AiServiceException;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.JobRepository;
import com.careeros.repository.JobRequirementRepository;
import com.careeros.repository.JobSkillRepository;
import com.careeros.repository.SkillRepository;
import com.careeros.service.ai.EmbeddingService;
import com.careeros.service.ai.JobExtraction;
import com.careeros.service.ai.OpenAiClient;
import com.careeros.service.ai.VectorStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class JobAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(JobAnalysisService.class);
    private static final String CACHE_PREFIX = "job-analysis:v1:";

    private final JobRepository jobRepository;
    private final JobRequirementRepository jobRequirementRepository;
    private final JobSkillRepository jobSkillRepository;
    private final SkillRepository skillRepository;
    private final SkillTaxonomyService skillTaxonomyService;
    private final OpenAiClient openAiClient;
    private final EmbeddingService embeddingService;
    private final VectorStore vectorStore;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    public JobAnalysisService(
            JobRepository jobRepository,
            JobRequirementRepository jobRequirementRepository,
            JobSkillRepository jobSkillRepository,
            SkillRepository skillRepository,
            SkillTaxonomyService skillTaxonomyService,
            OpenAiClient openAiClient,
            EmbeddingService embeddingService,
            VectorStore vectorStore,
            RedisTemplate<String, Object> redisTemplate,
            ObjectMapper objectMapper) {
        this.jobRepository = jobRepository;
        this.jobRequirementRepository = jobRequirementRepository;
        this.jobSkillRepository = jobSkillRepository;
        this.skillRepository = skillRepository;
        this.skillTaxonomyService = skillTaxonomyService;
        this.openAiClient = openAiClient;
        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public JobResponse analyzeAndSave(UUID userId, AnalyzeJobRequest request) {
        JobExtraction extraction = extractStructuredJob(request.description());

        Job job = Job.builder()
                .userId(userId)
                .title(request.title() != null && !request.title().isBlank() ? request.title() : extraction.title())
                .company(request.company() != null && !request.company().isBlank() ? request.company() : extraction.company())
                .rawDescription(request.description())
                .sourceType("PASTE")
                .minExperienceYears(extraction.minExperienceYears())
                .maxExperienceYears(extraction.maxExperienceYears())
                .educationRequirement(extraction.educationRequirement())
                .build();
        // saveAndFlush, not save: see ResumeParsingService.persistProfile — the raw-JDBC embedding
        // UPDATE in VectorStore needs the row to exist in the database already.
        job = jobRepository.saveAndFlush(job);

        if (extraction.responsibilities() != null) {
            for (String r : extraction.responsibilities()) {
                if (r == null || r.isBlank()) continue;
                jobRequirementRepository.save(JobRequirement.builder()
                        .jobId(job.getId()).requirementType("RESPONSIBILITY").description(r).build());
            }
        }
        if (extraction.keywords() != null) {
            for (String k : extraction.keywords()) {
                if (k == null || k.isBlank()) continue;
                jobRequirementRepository.save(JobRequirement.builder()
                        .jobId(job.getId()).requirementType("KEYWORD").description(k).build());
            }
        }
        Set<UUID> seen = new HashSet<>();
        saveJobSkills(job.getId(), extraction.requiredSkills(), "REQUIRED", seen);
        saveJobSkills(job.getId(), extraction.preferredSkills(), "PREFERRED", seen);

        String embeddingText = buildEmbeddingText(job, extraction);
        float[] embedding = embeddingService.embed(embeddingText);
        vectorStore.updateJobEmbedding(job.getId(), embedding);

        return getJob(userId, job.getId());
    }

    /** {@code seen} holds the job's skills saved so far: a job stores each skill once, so one the
     * model lists twice, or as both required and preferred, keeps its first (required) entry. */
    private void saveJobSkills(UUID jobId, List<JobExtraction.ExtractedJobSkill> skills, String importance, Set<UUID> seen) {
        if (skills == null) return;
        for (JobExtraction.ExtractedJobSkill s : skills) {
            if (s.name() == null || s.name().isBlank()) continue;
            Skill skill = skillTaxonomyService.resolve(s.name(), s.category());
            if (!seen.add(skill.getId())) continue;
            jobSkillRepository.save(JobSkill.builder()
                    .jobId(jobId).skillId(skill.getId()).importance(importance).build());
        }
    }

    private JobExtraction extractStructuredJob(String description) {
        String cacheKey = CACHE_PREFIX + EmbeddingService.sha256(description);
        try {
            Object cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached instanceof String cachedJson) {
                return objectMapper.readValue(cachedJson, JobExtraction.class);
            }
        } catch (Exception e) {
            log.warn("Redis unavailable for job-analysis cache read: {}", e.getMessage());
        }

        String system = """
                You are an expert technical recruiter. Extract structured requirements from this job
                description. Only extract what is stated or clearly implied — never invent requirements.
                Respond with a single JSON object matching exactly this shape:
                {
                  "title": "",
                  "company": "",
                  "minExperienceYears": 0.0,
                  "maxExperienceYears": 0.0,
                  "educationRequirement": "",
                  "responsibilities": [""],
                  "keywords": [""],
                  "requiredSkills": [{"name": "", "category": "one of: language, framework, database, cloud, tool, soft-skill"}],
                  "preferredSkills": [{"name": "", "category": "one of: language, framework, database, cloud, tool, soft-skill"}]
                }
                requiredSkills are must-have technologies stated as required/must-have. preferredSkills are
                nice-to-have/bonus technologies. keywords are important domain or technical terms an ATS
                would scan for. Use empty strings/arrays/0.0 when information is absent.
                """;
        String responseJson = openAiClient.chatJson(system, "Job description:\n\n" + description, 0.1);
        JobExtraction extraction;
        try {
            extraction = objectMapper.readValue(responseJson, JobExtraction.class);
        } catch (Exception e) {
            log.error("Failed to parse job extraction JSON from AI response", e);
            throw new AiServiceException("The AI provider returned a malformed job analysis. Please try again.");
        }

        try {
            redisTemplate.opsForValue().set(cacheKey, responseJson, Duration.ofHours(1));
        } catch (Exception e) {
            log.warn("Redis unavailable for job-analysis cache write: {}", e.getMessage());
        }
        return extraction;
    }

    private String buildEmbeddingText(Job job, JobExtraction extraction) {
        StringBuilder sb = new StringBuilder();
        sb.append(job.getTitle() != null ? job.getTitle() : "").append("\n");
        if (extraction.requiredSkills() != null) {
            sb.append("Required: ");
            extraction.requiredSkills().forEach(s -> sb.append(s.name()).append(", "));
            sb.append("\n");
        }
        if (extraction.preferredSkills() != null) {
            sb.append("Preferred: ");
            extraction.preferredSkills().forEach(s -> sb.append(s.name()).append(", "));
            sb.append("\n");
        }
        if (extraction.responsibilities() != null) {
            extraction.responsibilities().forEach(r -> sb.append(r).append("\n"));
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public JobResponse getJob(UUID userId, UUID jobId) {
        Job job = jobRepository.findByIdAndUserId(jobId, userId)
                .orElseThrow(() -> new NotFoundException("Job not found"));
        return toResponses(List.of(job)).get(0);
    }

    @Transactional(readOnly = true)
    public List<JobResponse> listJobs(UUID userId) {
        return toResponses(jobRepository.findByUserIdOrderByCreatedAtDesc(userId));
    }

    /**
     * Builds the responses for several jobs with a fixed number of queries (requirements, skills,
     * the skills' names), however many jobs and skills there are, rather than a few queries per
     * job and one per skill.
     */
    private List<JobResponse> toResponses(List<Job> jobs) {
        if (jobs.isEmpty()) {
            return List.of();
        }
        List<UUID> jobIds = jobs.stream().map(Job::getId).toList();
        Map<UUID, List<JobRequirement>> requirementsByJob = jobRequirementRepository.findByJobIdIn(jobIds).stream()
                .collect(Collectors.groupingBy(JobRequirement::getJobId));
        Map<UUID, List<JobSkill>> skillsByJob = jobSkillRepository.findByJobIdIn(jobIds).stream()
                .collect(Collectors.groupingBy(JobSkill::getJobId));
        Map<UUID, String> skillNames = SkillNames.byId(skillRepository, skillsByJob.values().stream()
                .flatMap(List::stream).map(JobSkill::getSkillId).toList());

        return jobs.stream().map(job -> {
            List<JobRequirement> requirements = requirementsByJob.getOrDefault(job.getId(), List.of());
            List<JobSkillDto> skillDtos = skillsByJob.getOrDefault(job.getId(), List.of()).stream()
                    .map(js -> new JobSkillDto(skillNames.getOrDefault(js.getSkillId(), "Unknown"), js.getImportance()))
                    .toList();
            List<String> responsibilities = requirements.stream()
                    .filter(r -> "RESPONSIBILITY".equals(r.getRequirementType()))
                    .map(JobRequirement::getDescription).toList();
            List<String> keywords = requirements.stream()
                    .filter(r -> "KEYWORD".equals(r.getRequirementType()))
                    .map(JobRequirement::getDescription).toList();
            return new JobResponse(
                    job.getId(), job.getTitle(), job.getCompany(), job.getRawDescription(),
                    job.getMinExperienceYears(), job.getMaxExperienceYears(), job.getEducationRequirement(),
                    skillDtos, responsibilities, keywords, job.getCreatedAt());
        }).toList();
    }
}
