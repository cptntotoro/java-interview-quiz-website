package com.example.quiz.content.imports.question.model;

import com.example.quiz.content.question.repository.QuestionLookupData;
import lombok.Builder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Подготовленные данные импорта вопросов
 *
 * @param rows                      строки для обработки
 * @param topicUuids                UUID тем
 * @param existingQuestions         список существующих вопросов
 * @param questionsInImportedTopics список вопросов в импортируемых темах
 * @param levelIds                  идентификаторы уровней
 */
@Builder
public record PreparedQuestionImport(
        List<QuestionImportRow> rows,
        Map<String, UUID> topicUuids,
        List<QuestionLookupData> existingQuestions,
        List<QuestionLookupData> questionsInImportedTopics,
        Map<String, Short> levelIds
) {
}