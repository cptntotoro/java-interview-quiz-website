package com.example.quiz.content.question.query;

import java.util.UUID;

/**
 * Пара для сопоставления в админской модели вопроса
 *
 * @param uuid      UUID пары
 * @param leftText  левая часть
 * @param rightText правая часть
 * @param sortOrder порядок
 */
public record AdminQuestionMatchingPairView(
        UUID uuid,
        String leftText,
        String rightText,
        int sortOrder
) {
}
