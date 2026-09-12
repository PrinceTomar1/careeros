package com.careeros.controller;

import com.careeros.dto.match.AnalyzeMatchRequest;
import com.careeros.dto.match.MatchAnalysisResponse;
import com.careeros.security.CurrentUser;
import com.careeros.service.MatchingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    private final MatchingService matchingService;

    public MatchController(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @PostMapping("/analyze")
    public ResponseEntity<MatchAnalysisResponse> analyze(@Valid @RequestBody AnalyzeMatchRequest request) {
        UUID userId = CurrentUser.get().userId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(matchingService.analyze(userId, request.resumeId(), request.jobId()));
    }

    @GetMapping
    public ResponseEntity<List<MatchAnalysisResponse>> list() {
        return ResponseEntity.ok(matchingService.listForUser(CurrentUser.get().userId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<MatchAnalysisResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(matchingService.getById(CurrentUser.get().userId(), id));
    }
}
