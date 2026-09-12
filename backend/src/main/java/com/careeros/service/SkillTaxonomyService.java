package com.careeros.service;

import com.careeros.entity.Skill;
import com.careeros.repository.SkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Resolves free-text skill names (as extracted by the LLM from resumes/jobs)
 * to a canonical Skill row, creating it on first sight. Keeps the taxonomy
 * self-building instead of requiring a hand-maintained master list.
 */
@Service
public class SkillTaxonomyService {

    private final SkillRepository skillRepository;
    private final ReentrantLock creationLock = new ReentrantLock();

    public SkillTaxonomyService(SkillRepository skillRepository) {
        this.skillRepository = skillRepository;
    }

    public static String normalize(String rawName) {
        return rawName.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9+#.]+", " ").trim();
    }

    @Transactional
    public Skill resolve(String rawName, String category) {
        String normalized = normalize(rawName);
        return skillRepository.findByNormalizedName(normalized)
                .orElseGet(() -> createSkill(rawName.trim(), normalized, category));
    }

    private Skill createSkill(String displayName, String normalized, String category) {
        creationLock.lock();
        try {
            return skillRepository.findByNormalizedName(normalized).orElseGet(() ->
                    skillRepository.save(Skill.builder()
                            .name(displayName)
                            .normalizedName(normalized)
                            .category(category)
                            .build()));
        } finally {
            creationLock.unlock();
        }
    }
}
