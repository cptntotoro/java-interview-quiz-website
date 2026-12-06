package com.example.quiz.content.question.repository;

import com.example.quiz.content.question.query.QuestionSortField;

/**
 * SQL-колонки сортировки вопросов
 *
 * <p>Единственное место, которое знает, каким колонкам соответствуют поля
 * сортировки API.
 */
final class QuestionSortColumns {

    private QuestionSortColumns() {
    }

    /**
     * Получить SQL-выражение сортировки
     *
     * @param field поле сортировки
     * @return выражение с алиасом таблицы вопросов
     */
    static String of(QuestionSortField field) {
        return switch (field) {
            case UUID -> "q.uuid";
            case SLUG -> "q.slug";
            case LEVEL -> "q.level_id";
            case CREATED -> "q.created_at";
            case UPDATED -> "q.updated_at";
        };
    }
}
