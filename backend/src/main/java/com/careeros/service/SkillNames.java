package com.careeros.service;

import com.careeros.entity.Skill;
import com.careeros.repository.SkillRepository;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Looks up many skill names in one query. Fetching them one {@code findById} at a time cost a
 * database round trip per skill: a 13-skill resume made 13 extra queries, several seconds whenever
 * the database is far from the server.
 */
final class SkillNames {

    private SkillNames() {
    }

    /** Skill name by id for the given ids; an id with no skill is simply absent from the map. */
    static Map<UUID, String> byId(SkillRepository skillRepository, Collection<UUID> skillIds) {
        if (skillIds.isEmpty()) {
            return Map.of();
        }
        return skillRepository.findAllById(new HashSet<>(skillIds)).stream()
                .collect(Collectors.toMap(Skill::getId, Skill::getName, (first, second) -> first));
    }
}
