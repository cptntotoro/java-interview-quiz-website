package com.example.quiz.content.question.repository;

import com.example.quiz.content.question.query.QuestionSortField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("QuestionSortColumns")
class QuestionSortColumnsTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "UUID, q.uuid",
            "SLUG, q.slug",
            "LEVEL, q.level_id",
            "CREATED, q.created_at",
            "UPDATED, q.updated_at"
    })
    @DisplayName("Маппит поле сортировки в SQL-колонку")
    void shouldMapFieldToColumn(QuestionSortField field, String column) {
        assertThat(QuestionSortColumns.of(field)).isEqualTo(column);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(QuestionSortField.class)
    @DisplayName("Каждое поле сортировки имеет непустую колонку")
    void shouldMapEveryField(QuestionSortField field) {
        assertThat(QuestionSortColumns.of(field)).startsWith("q.");
    }
}
