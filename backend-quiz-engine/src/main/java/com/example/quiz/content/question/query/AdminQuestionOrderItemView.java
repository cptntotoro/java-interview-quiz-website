package com.example.quiz.content.question.query;

import java.util.UUID;

/**
 * Элемент последовательности в админской модели вопроса
 *
 * @param uuid         UUID элемента
 * @param text         текст
 * @param correctOrder правильный порядок
 */
public record AdminQuestionOrderItemView(
        UUID uuid,
        String text,
        int correctOrder
) {
}
