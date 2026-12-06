package com.example.quiz.content.question.validation;

import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.MatchingPairData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("QuestionValidationRules")
class QuestionValidationRulesTest {

    private static QuestionContent text(QuestionType type, String referenceAnswer) {
        return new QuestionContent(type, referenceAnswer, List.of(), List.of(), List.of());
    }

    private static QuestionContent withOptions(QuestionType type, String referenceAnswer,
                                               QuestionContent.Option... options) {
        return new QuestionContent(type, referenceAnswer, List.of(options), List.of(), List.of());
    }

    private static QuestionContent withMatching(String referenceAnswer, MatchingPairData... pairs) {
        return new QuestionContent(
                QuestionType.MATCHING, referenceAnswer, List.of(), List.of(pairs), List.of());
    }

    private static QuestionContent withOrdering(String referenceAnswer, String... items) {
        return new QuestionContent(
                QuestionType.ORDERING, referenceAnswer, List.of(), List.of(), List.of(items));
    }

    private static QuestionContent.Option correct(String text) {
        return new QuestionContent.Option(text, true);
    }

    private static QuestionContent.Option incorrect(String text) {
        return new QuestionContent.Option(text, false);
    }

    @Nested
    @DisplayName("Общие проверки")
    class Common {

        @Test
        @DisplayName("Отклоняет отсутствующее содержимое")
        void shouldRejectNullContent() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("не задано");
        }

        @Test
        @DisplayName("Отклоняет отсутствующий тип вопроса")
        void shouldRejectNullType() {
            QuestionContent content = new QuestionContent(
                    null, "Answer", List.of(), List.of(), List.of());

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("тип вопроса");
        }

        @Test
        @DisplayName("Отклоняет варианты ответа у текстового типа")
        void shouldRejectOptionsForTextType() {
            QuestionContent content = withOptions(
                    QuestionType.FREE_TEXT, "Answer",
                    correct("A"), incorrect("B"));

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("options");
        }

        @Test
        @DisplayName("Отклоняет пары у типа с вариантами ответа")
        void shouldRejectMatchingPairsForOptionsType() {
            QuestionContent content = new QuestionContent(
                    QuestionType.SINGLE_CHOICE, null,
                    List.of(correct("A"), incorrect("B")),
                    List.of(new MatchingPairData("L", "R")),
                    List.of());

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("matchingPairs");
        }

        @Test
        @DisplayName("Отклоняет элементы порядка у типа с парами")
        void shouldRejectOrderItemsForMatchingType() {
            QuestionContent content = new QuestionContent(
                    QuestionType.MATCHING, null,
                    List.of(),
                    List.of(new MatchingPairData("L1", "R1"), new MatchingPairData("L2", "R2")),
                    List.of("First", "Second"));

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("orderItems");
        }
    }

    @Nested
    @DisplayName("Текстовые типы")
    class TextTypes {

        @ParameterizedTest(name = "{0}")
        @EnumSource(value = QuestionType.class, names = {"SELF_ASSESSMENT", "FREE_TEXT", "DEFINITION_TO_TERM"})
        @DisplayName("Принимает непустой referenceAnswer")
        void shouldAcceptTextAnswer(QuestionType type) {
            assertThatCode(() -> QuestionValidationRules.validate(text(type, "Answer")))
                    .doesNotThrowAnyException();
        }

        @ParameterizedTest(name = "answer = [{0}]")
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t", "\n"})
        @DisplayName("Отклоняет пустой referenceAnswer")
        void shouldRejectBlankTextAnswer(String referenceAnswer) {
            assertThatThrownBy(() -> QuestionValidationRules.validate(text(QuestionType.FREE_TEXT, referenceAnswer)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("referenceAnswer");
        }
    }

    @Nested
    @DisplayName("Типы с вариантами ответа")
    class Options {

        @Test
        @DisplayName("SINGLE_CHOICE принимает пустой referenceAnswer")
        void shouldAcceptBlankReferenceAnswerForSingleChoice() {
            assertThatCode(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.SINGLE_CHOICE, " ", correct("A"), incorrect("B"))))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("MULTIPLE_CHOICE принимает пустой referenceAnswer")
        void shouldAcceptBlankReferenceAnswerForMultipleChoice() {
            assertThatCode(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.MULTIPLE_CHOICE, " ", correct("A"), correct("B"))))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Отклоняет непустой referenceAnswer")
        void shouldRejectReferenceAnswer() {
            QuestionContent content = withOptions(
                    QuestionType.SINGLE_CHOICE, "Answer", correct("A"), incorrect("B"));

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("referenceAnswer");
        }

        @Test
        @DisplayName("Требует минимум два варианта")
        void shouldRequireTwoOptions() {
            QuestionContent content = withOptions(
                    QuestionType.SINGLE_CHOICE, null, correct("A"));

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("минимум 2");
        }

        @Test
        @DisplayName("Требует ровно два варианта для TRUE_FALSE")
        void shouldRequireExactlyTwoTrueFalseOptions() {
            QuestionContent content = withOptions(
                    QuestionType.TRUE_FALSE, null,
                    correct("True"), incorrect("False"), incorrect("Maybe"));

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("ровно 2");
        }

        @Test
        @DisplayName("Отклоняет пустой текст варианта")
        void shouldRejectBlankOptionText() {
            QuestionContent content = withOptions(
                    QuestionType.SINGLE_CHOICE, null, correct("A"), incorrect(" "));

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("не должны быть пустыми");
        }

        @Test
        @DisplayName("Отклоняет вариант с null-текстом")
        void shouldRejectNullOptionText() {
            QuestionContent content = withOptions(
                    QuestionType.SINGLE_CHOICE, null,
                    new QuestionContent.Option(null, true), incorrect("B"));

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("не должны быть пустыми");
        }

        @Test
        @DisplayName("Отклоняет дубликаты текстов вариантов с учётом trim")
        void shouldRejectDuplicateOptionTexts() {
            QuestionContent content = withOptions(
                    QuestionType.SINGLE_CHOICE, null, correct("A"), incorrect(" A "));

            assertThatThrownBy(() -> QuestionValidationRules.validate(content))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("уникальными");
        }

        @Test
        @DisplayName("Требует ровно один правильный вариант для SINGLE_CHOICE")
        void shouldRequireSingleCorrectOption() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.SINGLE_CHOICE, null, incorrect("A"), incorrect("B"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("ровно один");

            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.SINGLE_CHOICE, null, correct("A"), correct("B"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("ровно один");
        }

        @Test
        @DisplayName("Требует два правильных варианта для MULTIPLE_CHOICE")
        void shouldRequireTwoCorrectOptionsForMultipleChoice() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.MULTIPLE_CHOICE, null, correct("A"), incorrect("B"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("минимум 2 правильных");

            assertThatCode(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.MULTIPLE_CHOICE, null, correct("A"), correct("B"))))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("FIND_ERROR требует хотя бы один ошибочный и один неошибочный вариант")
        void shouldValidateFindError() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.FIND_ERROR, null, incorrect("A"), incorrect("B"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("хотя бы один ошибочный");

            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.FIND_ERROR, null, correct("A"), correct("B"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("хотя бы один неошибочный");

            assertThatCode(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.FIND_ERROR, null, correct("A"), incorrect("B"))))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("TRUE_FALSE принимает два взаимоисключающих варианта")
        void shouldAcceptTrueFalse() {
            assertThatCode(() -> QuestionValidationRules.validate(
                    withOptions(QuestionType.TRUE_FALSE, null, correct("True"), incorrect("False"))))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("MATCHING")
    class Matching {

        @Test
        @DisplayName("Принимает две уникальные непустые пары")
        void shouldAcceptValidPairs() {
            assertThatCode(() -> QuestionValidationRules.validate(
                    withMatching(null,
                            new MatchingPairData("L1", "R1"),
                            new MatchingPairData("L2", "R2"))))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Отклоняет непустой referenceAnswer")
        void shouldRejectReferenceAnswer() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withMatching("Answer",
                            new MatchingPairData("L1", "R1"),
                            new MatchingPairData("L2", "R2"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("referenceAnswer");
        }

        @Test
        @DisplayName("Принимает blank referenceAnswer")
        void shouldRejectBlankReferenceAnswer() {
            assertThatCode(() -> QuestionValidationRules.validate(
                    withMatching(" ",
                            new MatchingPairData("L1", "R1"),
                            new MatchingPairData("L2", "R2"))))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Требует минимум две пары")
        void shouldRequireTwoPairs() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withMatching(null, new MatchingPairData("L1", "R1"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("минимум 2");
        }

        @ParameterizedTest(name = "left = [{0}]")
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t"})
        @DisplayName("Отклоняет пустую левую часть пары")
        void shouldRejectBlankLeft(String left) {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withMatching(null,
                            new MatchingPairData(left, "R1"),
                            new MatchingPairData("L2", "R2"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("matching_left")
                    .hasMessageContaining("позиции 1");
        }

        @ParameterizedTest(name = "right = [{0}]")
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t"})
        @DisplayName("Отклоняет пустую правую часть пары")
        void shouldRejectBlankRight(String right) {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withMatching(null,
                            new MatchingPairData("L1", "R1"),
                            new MatchingPairData("L2", right))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("matching_right")
                    .hasMessageContaining("позиции 2");
        }

        @Test
        @DisplayName("Отклоняет дубликаты левых частей с учётом trim")
        void shouldRejectDuplicateLeft() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withMatching(null,
                            new MatchingPairData("L1", "R1"),
                            new MatchingPairData(" L1 ", "R2"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Левые значения");
        }

        @Test
        @DisplayName("Отклоняет дубликаты правых частей с учётом trim")
        void shouldRejectDuplicateRight() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withMatching(null,
                            new MatchingPairData("L1", "R1"),
                            new MatchingPairData("L2", " R1 "))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Правые значения");
        }
    }

    @Nested
    @DisplayName("ORDERING")
    class Ordering {

        @Test
        @DisplayName("Принимает два уникальных непустых элемента")
        void shouldAcceptValidItems() {
            assertThatCode(() -> QuestionValidationRules.validate(
                    withOrdering(null, "First", "Second")))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Отклоняет непустой referenceAnswer")
        void shouldRejectReferenceAnswer() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOrdering("Answer", "First", "Second")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("referenceAnswer");
        }

        @Test
        @DisplayName("Принимает blank referenceAnswer")
        void shouldRejectBlankReferenceAnswer() {
            assertThatCode(() -> QuestionValidationRules.validate(
                    withOrdering(" ", "First", "Second")))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Требует минимум два элемента")
        void shouldRequireTwoItems() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOrdering(null, "First")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("минимум 2");
        }

        @ParameterizedTest(name = "item = [{0}]")
        @ValueSource(strings = {"", " ", "\t"})
        @DisplayName("Отклоняет пустой элемент")
        void shouldRejectBlankItem(String item) {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOrdering(null, "First", item)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("ORDERING")
                    .hasMessageContaining("позиции 2");
        }

        @Test
        @DisplayName("Отклоняет дубликаты элементов с учётом trim")
        void shouldRejectDuplicateItems() {
            assertThatThrownBy(() -> QuestionValidationRules.validate(
                    withOrdering(null, "First", " First ")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("уникальными");
        }
    }
}
