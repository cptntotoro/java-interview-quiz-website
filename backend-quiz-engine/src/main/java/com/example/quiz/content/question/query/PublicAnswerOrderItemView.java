package com.example.quiz.content.question.query;

/**
 * Элемент последовательности в публичном ответе
 *
 * @param text         текст
 * @param correctOrder правильный порядок
 */
public record PublicAnswerOrderItemView(
        String text,
        int correctOrder
) {
}
