package com.careeros.controller;

import com.careeros.dto.interview.*;
import com.careeros.security.CurrentUser;
import com.careeros.service.InterviewService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

    private final InterviewService interviewService;

    public InterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    @PostMapping
    public ResponseEntity<InterviewSessionResponse> start(@Valid @RequestBody StartInterviewRequest request) {
        UUID userId = CurrentUser.get().userId();
        return ResponseEntity.status(HttpStatus.CREATED).body(interviewService.startInterview(userId, request));
    }

    @GetMapping
    public ResponseEntity<List<InterviewSessionResponse>> list() {
        return ResponseEntity.ok(interviewService.listSessions(CurrentUser.get().userId()));
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<InterviewSessionResponse> get(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(interviewService.getSession(CurrentUser.get().userId(), sessionId));
    }

    @PostMapping("/{sessionId}/questions/{questionId}/answer")
    public ResponseEntity<AnswerFeedbackResponse> submitAnswer(
            @PathVariable UUID sessionId, @PathVariable UUID questionId,
            @Valid @RequestBody SubmitAnswerRequest request) {
        UUID userId = CurrentUser.get().userId();
        return ResponseEntity.ok(interviewService.submitAnswer(userId, sessionId, questionId, request));
    }

    @GetMapping("/{sessionId}/report")
    public ResponseEntity<InterviewReportResponse> getReport(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(interviewService.getReport(CurrentUser.get().userId(), sessionId));
    }
}
