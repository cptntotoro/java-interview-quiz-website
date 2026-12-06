package com.example.quiz.content.question.validation;

import com.example.quiz.content.question.dto.admin.*;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.MatchingPairData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

@DisplayName("QuestionStructureValidator")
class QuestionStructureValidatorTest {

    private final QuestionStructureValidator validator = new QuestionStructureValidator();

    private static AdminQuestionCreateRequest create(QuestionType type,
                                                     String referenceAnswer,
                                                     List<AdminQuestionOptionRequest> options,
                                                     List<AdminQuestionMatchingPairRequest> pairs,
                                                     List<AdminQuestionOrderItemRequest> items) {
        return new AdminQuestionCreateRequest(
                UUID.randomUUID(), "slug", "Question", referenceAnswer, null,
                type, (short) 1, options, pairs, items);
    }

    @Nested
    @DisplayName("Создание")
    class Create {

        @Test
        @DisplayName("Маппит текстовый вопрос и нормализует null-списки")
        void shouldMapTextQuestion() {
            QuestionContent content = validator.validate(
                    create(QuestionType.FREE_TEXT, "Answer", null, null, null));

            assertThat(content.type()).isEqualTo(QuestionType.FREE_TEXT);
            assertThat(content.referenceAnswer()).isEqualTo("Answer");
            assertThat(content.options()).isEmpty();
            assertThat(content.matchingPairs()).isEmpty();
            assertThat(content.orderItems()).isEmpty();
        }

        @Test
        @DisplayName("Маппит варианты ответа")
        void shouldMapOptions() {
            QuestionContent content = validator.validate(create(
                    QuestionType.SINGLE_CHOICE, null,
                    List.of(new AdminQuestionOptionRequest("A", true),
                            new AdminQuestionOptionRequest("B", false)),
                    null, null));

            assertThat(content.options())
                    .extracting(QuestionContent.Option::text, QuestionContent.Option::answerKey)
                    .containsExactly(
                            tuple("A", true),
                            tuple("B", false));
        }

        @Test
        @DisplayName("Маппит пары сопоставления")
        void shouldMapMatchingPairs() {
            QuestionContent content = validator.validate(create(
                    QuestionType.MATCHING, null, null,
                    List.of(new AdminQuestionMatchingPairRequest("L1", "R1"),
                            new AdminQuestionMatchingPairRequest("L2", "R2")),
                    null));

            assertThat(content.matchingPairs())
                    .containsExactly(
                            new MatchingPairData("L1", "R1"),
                            new MatchingPairData("L2", "R2"));
        }

        @Test
        @DisplayName("Маппит элементы последовательности")
        void shouldMapOrderItems() {
            QuestionContent content = validator.validate(create(
                    QuestionType.ORDERING, null, null, null,
                    List.of(new AdminQuestionOrderItemRequest("First"),
                            new AdminQuestionOrderItemRequest("Second"))));

            assertThat(content.orderItems()).containsExactly("First", "Second");
        }

        @Test
        @DisplayName("Пробрасывает ошибку валидации")
        void shouldPropagateValidationError() {
            AdminQuestionCreateRequest request = create(
                    QuestionType.FREE_TEXT, " ", null, null, null);

            assertThatThrownBy(() -> validator.validate(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("referenceAnswer");
        }

        @Test
        @DisplayName("Пустой список вариантов не проходит валидацию")
        void shouldRejectEmptyOptions() {
            AdminQuestionCreateRequest request = create(
                    QuestionType.SINGLE_CHOICE, null, List.of(), null, null);

            assertThatThrownBy(() -> validator.validate(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("минимум 2");
        }
    }

    @Nested
    @DisplayName("Обновление")
    class Update {

        @Test
        @DisplayName("Маппит и валидирует запрос обновления")
        void shouldMapUpdateRequest() {
            AdminQuestionUpdateRequest request = new AdminQuestionUpdateRequest(
                    UUID.randomUUID(), "Question", null, "Explanation",
                    QuestionType.ORDERING, (short) 2, null, null,
                    List.of(new AdminQuestionOrderItemRequest("First"),
                            new AdminQuestionOrderItemRequest("Second")));

            QuestionContent content = validator.validate(request);

            assertThat(content.type()).isEqualTo(QuestionType.ORDERING);
            assertThat(content.referenceAnswer()).isNull();
            assertThat(content.orderItems()).containsExactly("First", "Second");
        }

        @Test
        @DisplayName("Пробрасывает ошибку валидации обновления")
        void shouldPropagateValidationError() {
            AdminQuestionUpdateRequest request = new AdminQuestionUpdateRequest(
                    UUID.randomUUID(), "Question", null, null,
                    QuestionType.SINGLE_CHOICE, (short) 2,
                    List.of(new AdminQuestionOptionRequest("A", true),
                            new AdminQuestionOptionRequest("B", true)),
                    null, null);

            assertThatThrownBy(() -> validator.validate(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("ровно один");
        }
    }
}
