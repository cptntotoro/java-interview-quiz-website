package com.example.quiz.content.question.query;

/**
 * Вариант ответа в публичном ответе
 *
 * @param text      текст
 * @param correct   правильный ли вариант
 * @param sortOrder порядок
 */
public record PublicAnswerOptionView(
        String text,
        boolean correct,
        int sortOrder
) {
}
