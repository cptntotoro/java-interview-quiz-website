package com.example.quiz.content.question.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Фабрики структуры вопроса")
class QuestionStructureEntityTest {

    private static final UUID QUESTION_UUID = UUID.randomUUID();

    @Test
    @DisplayName("QuestionOption.create заполняет поля")
    void shouldCreateOption() {
        QuestionOption option = QuestionOption.create(QUESTION_UUID, "Option", true, 3);

        assertThat(option.getUuid()).isNull();
        assertThat(option.getQuestionUuid()).isEqualTo(QUESTION_UUID);
        assertThat(option.getText()).isEqualTo("Option");
        assertThat(option.isCorrect()).isTrue();
        assertThat(option.getSortOrder()).isEqualTo(3);
    }

    @Test
    @DisplayName("QuestionMatchingPair.create заполняет поля")
    void shouldCreateMatchingPair() {
        QuestionMatchingPair pair = QuestionMatchingPair.create(QUESTION_UUID, "Left", "Right", 2);

        assertThat(pair.getUuid()).isNull();
        assertThat(pair.getQuestionUuid()).isEqualTo(QUESTION_UUID);
        assertThat(pair.getLeftText()).isEqualTo("Left");
        assertThat(pair.getRightText()).isEqualTo("Right");
        assertThat(pair.getSortOrder()).isEqualTo(2);
    }

    @Test
    @DisplayName("QuestionOrderItem.create заполняет поля")
    void shouldCreateOrderItem() {
        QuestionOrderItem item = QuestionOrderItem.create(QUESTION_UUID, "Step", 1);

        assertThat(item.getUuid()).isNull();
        assertThat(item.getQuestionUuid()).isEqualTo(QUESTION_UUID);
        assertThat(item.getText()).isEqualTo("Step");
        assertThat(item.getCorrectOrder()).isEqualTo(1);
    }
}
