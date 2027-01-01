package com.careeros.service;

import com.careeros.dto.chat.ChatMessageDto;
import com.careeros.dto.chat.ChatRequest;
import com.careeros.dto.chat.ChatResponse;
import com.careeros.entity.CandidateProfile;
import com.careeros.repository.CandidateProfileRepository;
import com.careeros.repository.CandidateSkillRepository;
import com.careeros.repository.SkillRepository;
import com.careeros.service.ai.OpenAiClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ChatService {

    private static final int MAX_HISTORY_MESSAGES = 12;

    private final CandidateProfileRepository candidateProfileRepository;
    private final CandidateSkillRepository candidateSkillRepository;
    private final SkillRepository skillRepository;
    private final OpenAiClient openAiClient;

    public ChatService(
            CandidateProfileRepository candidateProfileRepository,
            CandidateSkillRepository candidateSkillRepository,
            SkillRepository skillRepository,
            OpenAiClient openAiClient) {
        this.candidateProfileRepository = candidateProfileRepository;
        this.candidateSkillRepository = candidateSkillRepository;
        this.skillRepository = skillRepository;
        this.openAiClient = openAiClient;
    }

    @Transactional(readOnly = true)
    public ChatResponse chat(UUID userId, ChatRequest request) {
        String systemPrompt = buildSystemPrompt(userId);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));

        if (request.history() != null) {
            request.history().stream()
                    .skip(Math.max(0, request.history().size() - MAX_HISTORY_MESSAGES))
                    .forEach(m -> messages.add(Map.of("role", m.role(), "content", m.content())));
        }
        messages.add(Map.of("role", "user", "content", request.message()));

        String reply = openAiClient.chatWithHistory(messages, 0.4);
        return new ChatResponse(reply);
    }

    private String buildSystemPrompt(UUID userId) {
        StringBuilder sb = new StringBuilder("""
                You are the CareerOS AI career assistant — a concise, encouraging, practical career coach
                embedded in a job-search platform. Help with resume feedback, job search strategy, interview
                prep, and general career questions. Keep answers focused and actionable (a few sentences or
                a short list, not an essay) unless the user asks for depth. If you don't have enough context
                to answer specifically, ask a brief clarifying question rather than guessing.
                """);

        candidateProfileRepository.findFirstByUserIdOrderByCreatedAtDesc(userId).ifPresent(profile -> {
            sb.append("\nThe candidate's resume profile (use this to personalize advice, don't just repeat it back):\n");
            if (profile.getSummary() != null) {
                sb.append("Summary: ").append(profile.getSummary()).append("\n");
            }
            List<com.careeros.entity.CandidateSkill> candidateSkills =
                    candidateSkillRepository.findByCandidateProfileId(profile.getId());
            java.util.Map<java.util.UUID, String> names = SkillNames.byId(skillRepository,
                    candidateSkills.stream().map(com.careeros.entity.CandidateSkill::getSkillId).toList());
            List<String> skillNames = candidateSkills.stream()
                    .map(cs -> names.get(cs.getSkillId()))
                    .filter(java.util.Objects::nonNull)
                    .collect(Collectors.toList());
            if (!skillNames.isEmpty()) {
                sb.append("Skills: ").append(String.join(", ", skillNames)).append("\n");
            }
            if (profile.getTotalExperienceYears() != null) {
                sb.append("Experience: ~").append(profile.getTotalExperienceYears()).append(" years\n");
            }
        });

        return sb.toString();
    }
}
