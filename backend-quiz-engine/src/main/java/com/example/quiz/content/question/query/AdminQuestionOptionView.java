package com.example.quiz.content.question.query;

import java.util.UUID;

/**
 * Вариант ответа в админской модели вопроса
 *
 * @param uuid      UUID варианта
 * @param text      текст
 * @param correct   правильный ли вариант
 * @param sortOrder порядок
 */
public record AdminQuestionOptionView(
        UUID uuid,
        String text,
        boolean correct,
        int sortOrder
) {
}
