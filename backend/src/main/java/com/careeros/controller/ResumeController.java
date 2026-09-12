package com.careeros.controller;

import com.careeros.dto.resume.PasteResumeRequest;
import com.careeros.dto.resume.ResumeResponse;
import com.careeros.dto.resume.UpdateCandidateProfileRequest;
import com.careeros.security.CurrentUser;
import com.careeros.service.ResumeParsingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/resumes")
public class ResumeController {

    private final ResumeParsingService resumeParsingService;

    public ResumeController(ResumeParsingService resumeParsingService) {
        this.resumeParsingService = resumeParsingService;
    }

    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    public ResponseEntity<ResumeResponse> uploadResume(@RequestParam("file") MultipartFile file) {
        UUID userId = CurrentUser.get().userId();
        String text = resumeParsingService.extractTextFromPdf(file);
        ResumeResponse response = resumeParsingService.parseAndSave(userId, text, file.getOriginalFilename(), "UPLOAD");
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/paste")
    public ResponseEntity<ResumeResponse> pasteResume(@Valid @RequestBody PasteResumeRequest request) {
        UUID userId = CurrentUser.get().userId();
        ResumeResponse response = resumeParsingService.parseAndSave(userId, request.text(), null, "PASTE");
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<ResumeResponse>> listResumes() {
        return ResponseEntity.ok(resumeParsingService.listResumes(CurrentUser.get().userId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResumeResponse> getResume(@PathVariable UUID id) {
        return ResponseEntity.ok(resumeParsingService.getResume(CurrentUser.get().userId(), id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ResumeResponse> updateResume(
            @PathVariable UUID id, @RequestBody UpdateCandidateProfileRequest request) {
        return ResponseEntity.ok(resumeParsingService.updateProfile(CurrentUser.get().userId(), id, request));
    }
}
