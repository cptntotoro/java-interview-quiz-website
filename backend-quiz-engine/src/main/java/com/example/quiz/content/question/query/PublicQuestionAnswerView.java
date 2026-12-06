package com.example.quiz.content.question.query;

import com.example.quiz.content.question.entity.QuestionType;

import java.util.List;

/**
 * Модель ответа и объяснения опубликованного вопроса
 *
 * @param type            тип вопроса
 * @param referenceAnswer эталонный ответ
 * @param explanation     объяснение
 * @param options         варианты ответа
 * @param matchingPairs   пары для сопоставления
 * @param orderItems      элементы последовательности
 */
public record PublicQuestionAnswerView(
        QuestionType type,
        String referenceAnswer,
        String explanation,
        List<PublicAnswerOptionView> options,
        List<PublicAnswerMatchingPairView> matchingPairs,
        List<PublicAnswerOrderItemView> orderItems
) {
}
