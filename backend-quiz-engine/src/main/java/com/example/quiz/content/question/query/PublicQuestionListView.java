package com.example.quiz.content.question.query;

import com.example.quiz.content.question.entity.QuestionType;

import java.util.UUID;

/**
 * Запрос на предпросмотр вопроса (для списка)
 *
 * @param uuid      UUID вопроса
 * @param topicUuid UUID темы
 * @param topicSlug слаг темы
 * @param slug      слаг
 * @param question  вопрос
 * @param type      тип
 * @param levelId   идентификатор уровня
 * @param levelCode код уровня
 * @param levelName название уровня
 */
public record PublicQuestionListView(
        UUID uuid,
        UUID topicUuid,
        String topicSlug,
        String slug,
        String question,
        QuestionType type,
        Short levelId,
        String levelCode,
        String levelName
) {
}
