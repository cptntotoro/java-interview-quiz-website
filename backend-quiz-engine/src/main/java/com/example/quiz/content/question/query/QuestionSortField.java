package com.example.quiz.content.question.query;

/**
 * Поля сортировки вопросов
 *
 * <p>Перечисление не знает о SQL: физические колонки выбирает слой репозитория.
 */
public enum QuestionSortField {

    UUID,
    SLUG,
    LEVEL,
    CREATED,
    UPDATED
}
