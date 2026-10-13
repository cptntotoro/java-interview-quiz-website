package com.example.quiz.content.question.repository;

import java.util.UUID;

/**
 * Данные для поиска вопроса по слагу
 *
 * <p>Используется для быстрого разрешения slug → UUID и поиска вопросов
 * по темам. Не содержит текстовое содержимое вопроса — только идентификаторы.
 *
 * @param uuid       UUID вопроса
 * @param slug       стабильный идентификатор
 * @param topicUuid  UUID темы вопроса
 */
public record QuestionLookupData(
        UUID uuid,
        String slug,
        UUID topicUuid
) {
}
