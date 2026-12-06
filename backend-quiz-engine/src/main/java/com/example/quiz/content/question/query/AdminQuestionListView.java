package com.example.quiz.content.question.query;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.entity.QuestionType;

import java.time.Instant;
import java.util.UUID;

/**
 * Модель вопроса для списка в админке
 *
 * @param uuid        UUID вопроса
 * @param topicUuid   UUID темы
 * @param topicSlug   слаг темы
 * @param topicStatus статус темы
 * @param slug        слаг вопроса
 * @param question    вопрос
 * @param type        тип
 * @param levelId     идентификатор уровня
 * @param levelCode   код уровня
 * @param levelName   название уровня
 * @param status      статус
 * @param createdAt   время создания
 * @param updatedAt   время обновления
 */
public record AdminQuestionListView(
        UUID uuid,
        UUID topicUuid,
        String topicSlug,
        ContentStatus topicStatus,
        String slug,
        String question,
        QuestionType type,
        Short levelId,
        String levelCode,
        String levelName,
        ContentStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
