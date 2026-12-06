package com.example.quiz.content.question.validation;

import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.MatchingPairData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("QuestionContent")
class QuestionContentTest {

    @Test
    @DisplayName("Нормализует null-списки в пустые")
    void shouldNormalizeNullLists() {
        QuestionContent content = new QuestionContent(
                QuestionType.FREE_TEXT, "Answer", null, null, null);

        assertThat(content.options()).isEmpty();
        assertThat(content.matchingPairs()).isEmpty();
        assertThat(content.orderItems()).isEmpty();
    }

    @Test
    @DisplayName("Не зависит от изменения исходных списков")
    void shouldDefensivelyCopyLists() {
        List<QuestionContent.Option> options = new ArrayList<>();
        options.add(new QuestionContent.Option("A", true));

        QuestionContent content = new QuestionContent(
                QuestionType.SINGLE_CHOICE, null, options, null, null);

        options.add(new QuestionContent.Option("B", false));

        assertThat(content.options())
                .extracting(QuestionContent.Option::text)
                .containsExactly("A");
    }

    @Test
    @DisplayName("Возвращает неизменяемые списки")
    void shouldExposeImmutableLists() {
        QuestionContent content = new QuestionContent(
                QuestionType.FREE_TEXT, "Answer", List.of(), List.of(), List.of());

        assertThatThrownBy(() -> content.options().add(new QuestionContent.Option("A", true)))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> content.matchingPairs().add(new MatchingPairData("L", "R")))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> content.orderItems().add("First"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("Хранит признак правильного варианта")
    void shouldKeepAnswerKeyFlag() {
        QuestionContent.Option option = new QuestionContent.Option("A", true);

        assertThat(option.text()).isEqualTo("A");
        assertThat(option.answerKey()).isTrue();
    }

    @Test
    @DisplayName("Не допускает null-элементы в списках")
    void shouldRejectNullElements() {
        assertThatThrownBy(() -> new QuestionContent(
                QuestionType.ORDERING, null, null, null, java.util.Arrays.asList("First", null)))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("MatchingPairData поддерживает builder")
    void shouldBuildMatchingPair() {
        MatchingPairData pair = MatchingPairData.builder()
                .left("Term")
                .right("Definition")
                .build();

        assertThat(pair).isEqualTo(new MatchingPairData("Term", "Definition"));
    }
}
