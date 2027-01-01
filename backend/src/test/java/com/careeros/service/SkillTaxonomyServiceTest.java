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

    @Test
    void aVersionDoesNotMakeItAnotherSkill() {
        for (String java : new String[]{"Java 17+", "Java 17", "Java (17+)", "Java 8/11", "java v21"}) {
            assertEquals("java", SkillTaxonomyService.normalize(java), java);
        }
        assertEquals("spring boot", SkillTaxonomyService.normalize("Spring Boot 3.x"));
        assertEquals("python", SkillTaxonomyService.normalize("Python 3.11"));
        assertEquals("c++", SkillTaxonomyService.normalize("C++ 17"));
    }

    @Test
    void numbersThatArePartOfTheNameAreKept() {
        assertEquals("iso 27001", SkillTaxonomyService.normalize("ISO 27001"));
        assertEquals("office 365", SkillTaxonomyService.normalize("Office 365"));
        assertEquals("sql server 2019", SkillTaxonomyService.normalize("SQL Server 2019"));
        assertEquals("soc 2", SkillTaxonomyService.normalize("SOC 2"));
        assertEquals("s3", SkillTaxonomyService.normalize("S3"));
        assertEquals("log4j", SkillTaxonomyService.normalize("Log4j"));
    }
}
