package com.careeros.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SkillTaxonomyServiceTest {

    @Test
    void normalizesCaseAndWhitespace() {
        assertEquals("java", SkillTaxonomyService.normalize("  Java  "));
        assertEquals("spring boot", SkillTaxonomyService.normalize("Spring Boot"));
    }

    @Test
    void stripsPunctuationButKeepsMeaningfulSymbols() {
        assertEquals("c++", SkillTaxonomyService.normalize("C++"));
        assertEquals("c#", SkillTaxonomyService.normalize("C#"));
        assertEquals("node.js", SkillTaxonomyService.normalize("Node.js"));
    }

    @Test
    void treatsDifferentCasingAsTheSameSkill() {
        assertEquals(SkillTaxonomyService.normalize("PostgreSQL"), SkillTaxonomyService.normalize("postgresql"));
        assertEquals(SkillTaxonomyService.normalize("  React  "), SkillTaxonomyService.normalize("react"));
    }
}
