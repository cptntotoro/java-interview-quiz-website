package com.example.quiz.content.topic.dto;

import java.util.UUID;

/**
 * Результат каскадной архивации темы.
 *
 * @param operationId            идентификатор операции для отката
 * @param archivedTopics         сколько тем было архивировано
 * @param hiddenPublishedQuestions сколько опубликованных вопросов скрылось из каталога
 */
public record TopicArchiveResponse(
        UUID operationId,
        int archivedTopics,
        long hiddenPublishedQuestions
) {
}
