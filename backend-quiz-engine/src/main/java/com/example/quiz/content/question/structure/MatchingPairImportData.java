package com.example.quiz.content.question.structure;

import lombok.Builder;

/**
 * Пара для сопоставления в вопросе типа MATCHING
 *
 * @param left  левая часть пары (например, термин)
 * @param right правая часть пары (например, определение)
 */
@Builder
public record MatchingPairImportData(
        String left,
        String right
) {
}
