package com.example.quiz.content.question.repository;

import com.example.quiz.content.common.ContentStatus;

import java.util.UUID;

/**
 * Данные для поиска вопроса по слагу
 *
 * <p>Используется для быстрого разрешения slug → UUID, поиска вопросов
 * по темам и проверки статуса перед импортом. Не содержит текстовое
 * содержимое вопроса — только идентификаторы и статус.
 *
 * @param uuid      UUID вопроса
 * @param slug      стабильный идентификатор
 * @param topicUuid UUID темы вопроса
 * @param status    статус вопроса
 */
public record QuestionLookupData(
        UUID uuid,
        String slug,
        UUID topicUuid,
        ContentStatus status
) {
}
