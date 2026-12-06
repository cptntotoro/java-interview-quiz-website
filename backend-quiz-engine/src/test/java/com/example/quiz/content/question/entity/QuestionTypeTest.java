package com.example.quiz.content.question.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("QuestionType")
class QuestionTypeTest {

    @ParameterizedTest(name = "{0}")
    @EnumSource(QuestionType.class)
    @DisplayName("У типа ровно одна стратегия структуры ответа")
    void shouldHaveExactlyOneStructureStrategy(QuestionType type) {
        int strategies = (type.usesOptions() ? 1 : 0)
                + (type.usesMatchingPairs() ? 1 : 0)
                + (type.usesOrderItems() ? 1 : 0);

        if (type.requiresTextAnswer()) {
            assertThat(strategies).isZero();
        } else {
            assertThat(strategies).isEqualTo(1);
        }
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = QuestionType.class,
            names = {"SINGLE_CHOICE", "MULTIPLE_CHOICE", "TRUE_FALSE", "FIND_ERROR"})
    @DisplayName("Типы с вариантами ответа")
    void shouldUseOptions(QuestionType type) {
        assertThat(type.usesOptions()).isTrue();
        assertThat(type.usesMatchingPairs()).isFalse();
        assertThat(type.usesOrderItems()).isFalse();
        assertThat(type.requiresTextAnswer()).isFalse();
    }

    @Test
    @DisplayName("MATCHING использует только пары")
    void shouldUseMatchingPairs() {
        assertThat(QuestionType.MATCHING.usesOptions()).isFalse();
        assertThat(QuestionType.MATCHING.usesMatchingPairs()).isTrue();
        assertThat(QuestionType.MATCHING.usesOrderItems()).isFalse();
        assertThat(QuestionType.MATCHING.requiresTextAnswer()).isFalse();
    }

    @Test
    @DisplayName("ORDERING использует только элементы порядка")
    void shouldUseOrderItems() {
        assertThat(QuestionType.ORDERING.usesOptions()).isFalse();
        assertThat(QuestionType.ORDERING.usesMatchingPairs()).isFalse();
        assertThat(QuestionType.ORDERING.usesOrderItems()).isTrue();
        assertThat(QuestionType.ORDERING.requiresTextAnswer()).isFalse();
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = QuestionType.class,
            names = {"SELF_ASSESSMENT", "FREE_TEXT", "DEFINITION_TO_TERM"})
    @DisplayName("Текстовые типы требуют referenceAnswer")
    void shouldRequireTextAnswer(QuestionType type) {
        assertThat(type.usesOptions()).isFalse();
        assertThat(type.usesMatchingPairs()).isFalse();
        assertThat(type.usesOrderItems()).isFalse();
        assertThat(type.requiresTextAnswer()).isTrue();
    }
}
