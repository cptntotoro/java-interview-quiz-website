package com.example.quiz.content.question.query;

/**
 * Пара для сопоставления в публичном ответе
 *
 * @param leftText  левая часть
 * @param rightText правая часть
 * @param sortOrder порядок
 */
public record PublicAnswerMatchingPairView(
        String leftText,
        String rightText,
        int sortOrder
) {
}
