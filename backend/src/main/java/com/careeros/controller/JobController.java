package com.careeros.controller;

import com.careeros.dto.job.AnalyzeJobRequest;
import com.careeros.dto.job.JobResponse;
import com.careeros.security.CurrentUser;
import com.careeros.service.JobAnalysisService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobAnalysisService jobAnalysisService;

    public JobController(JobAnalysisService jobAnalysisService) {
        this.jobAnalysisService = jobAnalysisService;
    }

    @PostMapping("/analyze")
    public ResponseEntity<JobResponse> analyzeJob(@Valid @RequestBody AnalyzeJobRequest request) {
        UUID userId = CurrentUser.get().userId();
        return ResponseEntity.status(HttpStatus.CREATED).body(jobAnalysisService.analyzeAndSave(userId, request));
    }

    @GetMapping
    public ResponseEntity<List<JobResponse>> listJobs() {
        return ResponseEntity.ok(jobAnalysisService.listJobs(CurrentUser.get().userId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJob(@PathVariable UUID id) {
        return ResponseEntity.ok(jobAnalysisService.getJob(CurrentUser.get().userId(), id));
    }
}
