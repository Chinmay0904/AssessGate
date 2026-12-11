package com.assessify.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Branch badge helper")
class SubjectBadgeTest {

    private final SubjectBadge badge = new SubjectBadge();

    @Test
    @DisplayName("a computer engineering title becomes COMP")
    void computerTitle() {
        String title = "BE Computer Engineering: Operating Systems, DBMS & Algorithms";

        assertThat(badge.code(title)).isEqualTo("COMP");
        assertThat(badge.label(title)).isEqualTo("Computer Engineering");
        assertThat(badge.tone(title)).isEqualTo("comp");
    }

    @Test
    @DisplayName("an information technology title becomes IT")
    void informationTechnologyTitle() {
        String title = "BE Information Technology: Cloud Computing & Networks";

        assertThat(badge.code(title)).isEqualTo("IT");
        assertThat(badge.label(title)).isEqualTo("Information Technology");
        assertThat(badge.tone(title)).isEqualTo("it");
    }

    @Test
    @DisplayName("an EXTC title becomes EXTC")
    void extcTitle() {
        String title = "BE EXTC Engineering: Signals & Digital Communication";

        assertThat(badge.code(title)).isEqualTo("EXTC");
        assertThat(badge.label(title)).isEqualTo("EXTC Engineering");
        assertThat(badge.tone(title)).isEqualTo("extc");
    }

    @Test
    @DisplayName("an AI and data science title becomes AI & DS")
    void aiTitle() {
        String title = "BE AI & Data Science: Machine Learning";

        assertThat(badge.code(title)).isEqualTo("AI & DS");
        assertThat(badge.label(title)).isEqualTo("AI & Data Science");
        assertThat(badge.tone(title)).isEqualTo("aids");
    }

    @Test
    @DisplayName("an unknown or missing title falls back to the neutral GEN badge")
    void unknownTitle() {
        assertThat(badge.code("General aptitude test")).isEqualTo("GEN");
        assertThat(badge.label("General aptitude test")).isEqualTo("General");
        assertThat(badge.tone("General aptitude test")).isEqualTo("gen");
        assertThat(badge.code(null)).isEqualTo("GEN");
        assertThat(badge.tone(null)).isEqualTo("gen");
    }
}
