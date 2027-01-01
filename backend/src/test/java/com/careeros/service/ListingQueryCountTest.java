package com.careeros.service;

import com.careeros.dto.job.JobResponse;
import com.careeros.dto.job.JobSkillDto;
import com.careeros.dto.resume.CandidateSkillDto;
import com.careeros.dto.resume.ResumeResponse;
import com.careeros.entity.CandidateProfile;
import com.careeros.entity.CandidateSkill;
import com.careeros.entity.Job;
import com.careeros.entity.JobRequirement;
import com.careeros.entity.JobSkill;
import com.careeros.entity.Resume;
import com.careeros.entity.Skill;
import com.careeros.repository.CandidateProfileRepository;
import com.careeros.repository.CandidateSkillRepository;
import com.careeros.repository.JobRepository;
import com.careeros.repository.JobRequirementRepository;
import com.careeros.repository.JobSkillRepository;
import com.careeros.repository.ResumeRepository;
import com.careeros.repository.SkillRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Listing resumes and jobs must cost a fixed number of queries, whatever the number of items and
 * skills. Each query is a round trip to the database, and the live deployment's database is far
 * from its server (~200 ms a round trip): the old one-query-per-skill listing took over 4 seconds
 * for a single resume with 13 skills.
 */
class ListingQueryCountTest {

    private final UUID userId = UUID.randomUUID();
    private final Skill java = Skill.builder().id(UUID.randomUUID()).name("Java").build();
    private final Skill kafka = Skill.builder().id(UUID.randomUUID()).name("Kafka").build();
    private final Skill sql = Skill.builder().id(UUID.randomUUID()).name("SQL").build();

    @Test
    void listingResumesLooksUpProfilesSkillsAndNamesOnceEachForAllResumes() {
        ResumeRepository resumes = mock(ResumeRepository.class);
        CandidateProfileRepository profiles = mock(CandidateProfileRepository.class);
        CandidateSkillRepository candidateSkills = mock(CandidateSkillRepository.class);
        SkillRepository skills = mock(SkillRepository.class);
        ResumeParsingService service = new ResumeParsingService(resumes, profiles, candidateSkills, skills,
                null, null, null, null, null);

        Resume first = Resume.builder().id(UUID.randomUUID()).userId(userId).status("PARSED").createdAt(Instant.now()).build();
        Resume second = Resume.builder().id(UUID.randomUUID()).userId(userId).status("PARSED").createdAt(Instant.now()).build();
        Resume unparsed = Resume.builder().id(UUID.randomUUID()).userId(userId).status("FAILED").createdAt(Instant.now()).build();
        CandidateProfile firstProfile = CandidateProfile.builder().id(UUID.randomUUID()).resumeId(first.getId()).build();
        CandidateProfile secondProfile = CandidateProfile.builder().id(UUID.randomUUID()).resumeId(second.getId()).build();
        when(resumes.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(first, second, unparsed));
        when(profiles.findByResumeIdIn(anyCollection())).thenReturn(List.of(firstProfile, secondProfile));
        when(candidateSkills.findByCandidateProfileIdIn(anyCollection())).thenReturn(List.of(
                CandidateSkill.builder().candidateProfileId(firstProfile.getId()).skillId(java.getId()).build(),
                CandidateSkill.builder().candidateProfileId(firstProfile.getId()).skillId(kafka.getId()).build(),
                CandidateSkill.builder().candidateProfileId(secondProfile.getId()).skillId(sql.getId()).build()));
        when(skills.findAllById(any())).thenReturn(List.of(java, kafka, sql));

        List<ResumeResponse> listed = service.listResumes(userId);

        // Order kept, each resume with exactly its own skills, the unparsed one with none.
        assertThat(listed).extracting(ResumeResponse::id).containsExactly(first.getId(), second.getId(), unparsed.getId());
        assertThat(listed.get(0).skills()).extracting(CandidateSkillDto::name).containsExactly("Java", "Kafka");
        assertThat(listed.get(1).skills()).extracting(CandidateSkillDto::name).containsExactly("SQL");
        assertThat(listed.get(2).skills()).isEmpty();
        verify(profiles, times(1)).findByResumeIdIn(anyCollection());
        verify(candidateSkills, times(1)).findByCandidateProfileIdIn(anyCollection());
        verify(skills, times(1)).findAllById(any());
        verify(skills, never()).findById(any());
    }

    @Test
    void listingJobsLooksUpRequirementsSkillsAndNamesOnceEachForAllJobs() {
        JobRepository jobs = mock(JobRepository.class);
        JobRequirementRepository requirements = mock(JobRequirementRepository.class);
        JobSkillRepository jobSkills = mock(JobSkillRepository.class);
        SkillRepository skills = mock(SkillRepository.class);
        JobAnalysisService service = new JobAnalysisService(jobs, requirements, jobSkills, skills,
                null, null, null, null, null, null);

        Job backend = Job.builder().id(UUID.randomUUID()).userId(userId).title("Backend").build();
        Job data = Job.builder().id(UUID.randomUUID()).userId(userId).title("Data").build();
        when(jobs.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(backend, data));
        when(requirements.findByJobIdIn(anyCollection())).thenReturn(List.of(
                JobRequirement.builder().jobId(backend.getId()).requirementType("RESPONSIBILITY").description("Own payments").build(),
                JobRequirement.builder().jobId(data.getId()).requirementType("KEYWORD").description("forecasting").build()));
        when(jobSkills.findByJobIdIn(anyCollection())).thenReturn(List.of(
                JobSkill.builder().jobId(backend.getId()).skillId(java.getId()).importance("REQUIRED").build(),
                JobSkill.builder().jobId(backend.getId()).skillId(kafka.getId()).importance("PREFERRED").build(),
                JobSkill.builder().jobId(data.getId()).skillId(sql.getId()).importance("REQUIRED").build()));
        when(skills.findAllById(any())).thenReturn(List.of(java, kafka, sql));

        List<JobResponse> listed = service.listJobs(userId);

        assertThat(listed).extracting(JobResponse::title).containsExactly("Backend", "Data");
        assertThat(listed.get(0).skills()).extracting(JobSkillDto::name).containsExactly("Java", "Kafka");
        assertThat(listed.get(0).responsibilities()).containsExactly("Own payments");
        assertThat(listed.get(1).skills()).extracting(JobSkillDto::name).containsExactly("SQL");
        assertThat(listed.get(1).keywords()).containsExactly("forecasting");
        verify(requirements, times(1)).findByJobIdIn(anyCollection());
        verify(jobSkills, times(1)).findByJobIdIn(anyCollection());
        verify(skills, times(1)).findAllById(any());
        verify(skills, never()).findById(any());
    }
}
