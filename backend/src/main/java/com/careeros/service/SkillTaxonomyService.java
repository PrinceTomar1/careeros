package com.careeros.service;

import com.careeros.entity.Skill;
import com.careeros.repository.SkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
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

    /** One or more trailing versions: "17+", "3.x", "v2.1", "(8/11)". At most two digits before the
     * dot, so names such as "ISO 27001", "Office 365" and "SQL Server 2019" are left alone. */
    private static final String VERSION_SUFFIX = "(?i)(?:[\\s(/,]+v?\\d{1,2}(?:\\.(?:\\d+|x))*\\+?\\)?)+$";

    /** Names whose number is part of what they are, not a version. */
    private static final Set<String> NUMBER_IS_PART_OF_NAME = Set.of("soc", "web", "industry");

    /**
     * The key two spellings of one skill share. A version is not part of it: a job asking for
     * "Java 17+" and a resume listing "Java" name the same skill, and used to count as a missing one.
     */
    public static String normalize(String rawName) {
        return clean(withoutVersion(rawName));
    }

    private static String clean(String name) {
        return name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9+#.]+", " ").trim();
    }

    private static String withoutVersion(String rawName) {
        String name = rawName.trim();
        String stripped = name.replaceFirst(VERSION_SUFFIX, "").trim();
        return clean(stripped).isEmpty() || NUMBER_IS_PART_OF_NAME.contains(clean(stripped)) ? name : stripped;
    }

    @Transactional
    public Skill resolve(String rawName, String category) {
        String normalized = normalize(rawName);
        return skillRepository.findByNormalizedName(normalized)
                .orElseGet(() -> createSkill(withoutVersion(rawName), normalized, category));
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
