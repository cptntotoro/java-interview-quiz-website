package com.example.quiz.content.question.query;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.entity.QuestionType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Модель вопроса из БД для детального просмотра в админке
 *
 * @param uuid            UUID вопроса
 * @param topicUuid       UUID темы
 * @param topicSlug       слаг темы
 * @param topicStatus     статус темы
 * @param slug            слаг вопроса
 * @param question        текст вопроса
 * @param referenceAnswer эталонный ответ
 * @param explanation     объяснение
 * @param type            тип вопроса
 * @param levelId         идентификатор уровня
 * @param levelCode       код уровня
 * @param levelName       название уровня
 * @param status          статус
 * @param createdAt       время создания
 * @param updatedAt       время обновления
 * @param publishedAt     время публикации
 * @param options         варианты ответа
 * @param matchingPairs   пары для сопоставления
 * @param orderItems      элементы последовательности
 */
public record AdminQuestionDetailsView(
        UUID uuid,
        UUID topicUuid,
        String topicSlug,
        ContentStatus topicStatus,
        String slug,
        String question,
        String referenceAnswer,
        String explanation,
        QuestionType type,
        Short levelId,
        String levelCode,
        String levelName,
        ContentStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt,
        List<AdminQuestionOptionView> options,
        List<AdminQuestionMatchingPairView> matchingPairs,
        List<AdminQuestionOrderItemView> orderItems
) {
}
