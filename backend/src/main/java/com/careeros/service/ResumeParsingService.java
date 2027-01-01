package com.careeros.service;

import com.careeros.dto.resume.CandidateSkillDto;
import com.careeros.dto.resume.ResumeResponse;
import com.careeros.dto.resume.UpdateCandidateProfileRequest;
import com.careeros.entity.*;
import com.careeros.exception.ApiExceptions.AiServiceException;
import com.careeros.exception.ApiExceptions.BadRequestException;
import com.careeros.exception.ApiExceptions.NotFoundException;
import com.careeros.repository.*;
import com.careeros.service.ai.EmbeddingService;
import com.careeros.service.ai.OpenAiClient;
import com.careeros.service.ai.ResumeExtraction;
import com.careeros.service.ai.VectorStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ResumeParsingService {

    private static final Logger log = LoggerFactory.getLogger(ResumeParsingService.class);

    private final ResumeRepository resumeRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final CandidateSkillRepository candidateSkillRepository;
    private final SkillRepository skillRepository;
    private final SkillTaxonomyService skillTaxonomyService;
    private final OpenAiClient openAiClient;
    private final EmbeddingService embeddingService;
    private final VectorStore vectorStore;
    private final ObjectMapper objectMapper;

    public ResumeParsingService(
            ResumeRepository resumeRepository,
            CandidateProfileRepository candidateProfileRepository,
            CandidateSkillRepository candidateSkillRepository,
            SkillRepository skillRepository,
            SkillTaxonomyService skillTaxonomyService,
            OpenAiClient openAiClient,
            EmbeddingService embeddingService,
            VectorStore vectorStore,
            ObjectMapper objectMapper) {
        this.resumeRepository = resumeRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.candidateSkillRepository = candidateSkillRepository;
        this.skillRepository = skillRepository;
        this.skillTaxonomyService = skillTaxonomyService;
        this.openAiClient = openAiClient;
        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
        this.objectMapper = objectMapper;
    }

    public String extractTextFromPdf(MultipartFile file) {
        if (file.isEmpty()) {
            throw new BadRequestException("The uploaded file is empty");
        }
        if (!"application/pdf".equals(file.getContentType())
                && !file.getOriginalFilename().toLowerCase().endsWith(".pdf")) {
            throw new BadRequestException("Only PDF files are supported for resume upload");
        }
        try (PDDocument document = Loader.loadPDF(file.getBytes())) {
            if (document.isEncrypted()) {
                throw new BadRequestException("This PDF is password-protected. Please upload an unprotected file.");
            }
            String text = new PDFTextStripper().getText(document);
            if (text == null || text.isBlank() || text.trim().length() < 50) {
                throw new BadRequestException(
                        "Could not extract readable text from this PDF. It may be a scanned image — try pasting your resume text instead.");
            }
            return text;
        } catch (BadRequestException e) {
            throw e;
        } catch (IOException e) {
            log.warn("Failed to parse uploaded PDF", e);
            throw new BadRequestException("This file could not be read as a PDF. Please check the file and try again.");
        }
    }

    @Transactional
    public ResumeResponse parseAndSave(UUID userId, String rawText, String originalFilename, String sourceType) {
        Resume resume = Resume.builder()
                .userId(userId)
                .originalFilename(originalFilename)
                .rawText(rawText)
                .sourceType(sourceType)
                .status("PARSED")
                .build();
        resume = resumeRepository.save(resume);

        ResumeExtraction extraction = extractStructuredResume(rawText);
        CandidateProfile profile = persistProfile(userId, resume.getId(), extraction);

        embedProfile(profile, extraction);

        return toResponse(resume, profile, extraction.skills().stream()
                .map(s -> new CandidateSkillDto(s.name(), s.category(), s.proficiency(), s.evidence()))
                .toList());
    }

    private ResumeExtraction extractStructuredResume(String rawText) {
        String system = """
                You are an expert technical resume parser. Extract structured information from the
                candidate's resume text. Only extract information that is actually present in the text —
                never invent institutions, employers, dates, or skills that are not stated or clearly implied.
                Respond with a single JSON object matching exactly this shape:
                {
                  "summary": "2-3 sentence professional summary written from the resume content",
                  "education": [{"degree": "", "institution": "", "fieldOfStudy": "", "startYear": "", "endYear": "", "gpa": ""}],
                  "experience": [{"title": "", "company": "", "startDate": "", "endDate": "", "description": "", "technologies": [""]}],
                  "projects": [{"name": "", "description": "", "technologies": [""], "url": ""}],
                  "certifications": [{"name": "", "issuer": "", "year": ""}],
                  "achievements": [""],
                  "totalExperienceYears": 0.0,
                  "skills": [{"name": "", "category": "one of: language, framework, database, cloud, tool, soft-skill", "proficiency": "one of: beginner, intermediate, advanced, expert", "evidence": "short quote or reference from the resume supporting this skill"}]
                }
                Use empty strings/arrays for fields with no information. totalExperienceYears is your best
                numeric estimate of total professional (non-internship) experience in years, based on the
                dates given.
                """;
        String responseJson = openAiClient.chatJson(system, "Resume text:\n\n" + rawText, 0.1);
        try {
            return objectMapper.readValue(responseJson, ResumeExtraction.class);
        } catch (Exception e) {
            log.error("Failed to parse resume extraction JSON from AI response", e);
            throw new AiServiceException("The AI provider returned a malformed resume analysis. Please try again.");
        }
    }

    private CandidateProfile persistProfile(UUID userId, UUID resumeId, ResumeExtraction extraction) {
        CandidateProfile profile = CandidateProfile.builder()
                .resumeId(resumeId)
                .userId(userId)
                .summary(extraction.summary())
                .education(extraction.education() == null ? List.of() : extraction.education())
                .experience(extraction.experience() == null ? List.of() : extraction.experience())
                .projects(extraction.projects() == null ? List.of() : extraction.projects())
                .certifications(extraction.certifications() == null ? List.of() : extraction.certifications())
                .achievements(extraction.achievements() == null ? List.of() : extraction.achievements())
                .totalExperienceYears(extraction.totalExperienceYears())
                .build();
        // saveAndFlush, not save: the embedding is written afterwards by a raw-JDBC UPDATE in
        // VectorStore, which can only see the row once Hibernate has actually INSERTed it.
        profile = candidateProfileRepository.saveAndFlush(profile);

        if (extraction.skills() != null) {
            Set<UUID> seen = new HashSet<>();
            for (ResumeExtraction.ExtractedSkill s : extraction.skills()) {
                if (s.name() == null || s.name().isBlank()) continue;
                Skill skill = skillTaxonomyService.resolve(s.name(), s.category());
                if (!seen.add(skill.getId())) continue; // the same skill under another spelling
                candidateSkillRepository.save(CandidateSkill.builder()
                        .candidateProfileId(profile.getId())
                        .skillId(skill.getId())
                        .proficiency(s.proficiency())
                        .evidence(s.evidence())
                        .build());
            }
        }
        return profile;
    }

    private void embedProfile(CandidateProfile profile, ResumeExtraction extraction) {
        String embeddingText = buildEmbeddingText(extraction);
        float[] embedding = embeddingService.embed(embeddingText);
        vectorStore.updateCandidateProfileEmbedding(profile.getId(), embedding);
    }

    private String buildEmbeddingText(ResumeExtraction extraction) {
        StringBuilder sb = new StringBuilder();
        if (extraction.summary() != null) sb.append(extraction.summary()).append("\n");
        if (extraction.skills() != null) {
            sb.append("Skills: ");
            extraction.skills().forEach(s -> sb.append(s.name()).append(", "));
            sb.append("\n");
        }
        if (extraction.experience() != null) {
            extraction.experience().forEach(e -> sb.append(e.getTitle()).append(" at ").append(e.getCompany())
                    .append(": ").append(e.getDescription()).append("\n"));
        }
        if (extraction.projects() != null) {
            extraction.projects().forEach(p -> sb.append("Project ").append(p.getName()).append(": ")
                    .append(p.getDescription()).append("\n"));
        }
        return sb.toString();
    }

    @Transactional
    public ResumeResponse updateProfile(UUID userId, UUID resumeId, UpdateCandidateProfileRequest request) {
        Resume resume = resumeRepository.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new NotFoundException("Resume not found"));
        CandidateProfile profile = candidateProfileRepository.findByResumeId(resumeId)
                .orElseThrow(() -> new NotFoundException("Candidate profile not found for this resume"));

        if (request.summary() != null) profile.setSummary(request.summary());
        if (request.education() != null) profile.setEducation(request.education());
        if (request.experience() != null) profile.setExperience(request.experience());
        if (request.projects() != null) profile.setProjects(request.projects());
        if (request.certifications() != null) profile.setCertifications(request.certifications());
        if (request.achievements() != null) profile.setAchievements(request.achievements());
        if (request.totalExperienceYears() != null) profile.setTotalExperienceYears(request.totalExperienceYears());
        profile = candidateProfileRepository.save(profile);

        if (request.skills() != null) {
            candidateSkillRepository.deleteByCandidateProfileId(profile.getId());
            Set<UUID> seen = new HashSet<>();
            for (CandidateSkillDto s : request.skills()) {
                if (s.name() == null || s.name().isBlank()) continue;
                Skill skill = skillTaxonomyService.resolve(s.name(), s.category());
                if (!seen.add(skill.getId())) continue;
                candidateSkillRepository.save(CandidateSkill.builder()
                        .candidateProfileId(profile.getId())
                        .skillId(skill.getId())
                        .proficiency(s.proficiency())
                        .evidence(s.evidence())
                        .build());
            }
        }

        // Re-embed since the profile content changed
        List<CandidateSkill> skills = candidateSkillRepository.findByCandidateProfileId(profile.getId());
        String embeddingText = profile.getSummary() + "\n" + skills.stream()
                .map(cs -> cs.getEvidence() == null ? "" : cs.getEvidence())
                .reduce("", (a, b) -> a + " " + b);
        float[] embedding = embeddingService.embed(embeddingText);
        vectorStore.updateCandidateProfileEmbedding(profile.getId(), embedding);

        return getResume(userId, resumeId);
    }

    @Transactional(readOnly = true)
    public ResumeResponse getResume(UUID userId, UUID resumeId) {
        Resume resume = resumeRepository.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new NotFoundException("Resume not found"));
        return toResponses(List.of(resume)).get(0);
    }

    @Transactional(readOnly = true)
    public List<ResumeResponse> listResumes(UUID userId) {
        return toResponses(resumeRepository.findByUserIdOrderByCreatedAtDesc(userId));
    }

    /**
     * Builds the responses for several resumes with a fixed number of queries (profiles, their
     * skills, the skills' names), however many resumes and skills there are, rather than a few
     * queries per resume and one per skill.
     */
    private List<ResumeResponse> toResponses(List<Resume> resumes) {
        if (resumes.isEmpty()) {
            return List.of();
        }
        Map<UUID, CandidateProfile> profileByResume = candidateProfileRepository
                .findByResumeIdIn(resumes.stream().map(Resume::getId).toList()).stream()
                .collect(Collectors.toMap(CandidateProfile::getResumeId, p -> p, (first, second) -> first));
        Map<UUID, List<CandidateSkill>> skillsByProfile = profileByResume.isEmpty() ? Map.of()
                : candidateSkillRepository.findByCandidateProfileIdIn(
                                profileByResume.values().stream().map(CandidateProfile::getId).toList()).stream()
                        .collect(Collectors.groupingBy(CandidateSkill::getCandidateProfileId));
        Map<UUID, String> skillNames = SkillNames.byId(skillRepository, skillsByProfile.values().stream()
                .flatMap(List::stream).map(CandidateSkill::getSkillId).toList());

        return resumes.stream().map(resume -> {
            CandidateProfile profile = profileByResume.get(resume.getId());
            List<CandidateSkillDto> skills = profile == null ? List.of()
                    : skillsByProfile.getOrDefault(profile.getId(), List.of()).stream()
                            .map(cs -> new CandidateSkillDto(skillNames.getOrDefault(cs.getSkillId(), "Unknown"),
                                    null, cs.getProficiency(), cs.getEvidence()))
                            .toList();
            return toResponse(resume, profile, skills);
        }).toList();
    }

    @Transactional(readOnly = true)
    public UUID getLatestResumeId(UUID userId) {
        return resumeRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)
                .map(Resume::getId)
                .orElseThrow(() -> new NotFoundException("No resume found. Upload or paste a resume first."));
    }

    private ResumeResponse toResponse(Resume resume, CandidateProfile profile, List<CandidateSkillDto> skills) {
        if (profile == null) {
            return new ResumeResponse(
                    resume.getId(), null, resume.getOriginalFilename(), resume.getRawText(), resume.getStatus(),
                    resume.getCreatedAt(), null, List.of(), List.of(), List.of(), List.of(), List.of(), null, List.of());
        }
        return new ResumeResponse(
                resume.getId(),
                profile.getId(),
                resume.getOriginalFilename(),
                resume.getRawText(),
                resume.getStatus(),
                resume.getCreatedAt(),
                profile.getSummary(),
                profile.getEducation(),
                profile.getExperience(),
                profile.getProjects(),
                profile.getCertifications(),
                profile.getAchievements(),
                profile.getTotalExperienceYears(),
                skills);
    }
}
