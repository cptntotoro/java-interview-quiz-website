package com.example.quiz.content.question.query;

import com.example.quiz.content.question.entity.QuestionType;

import java.util.UUID;

/**
 * Модель публичного содержания вопроса
 *
 * <p>Ответ и объяснение сюда не входят: они раскрываются только через отдельный endpoint {@code /answer}
 *
 * @param uuid      UUID вопроса
 * @param topicUuid UUID темы
 * @param topicSlug слаг темы
 * @param slug      слаг
 * @param question  вопрос
 * @param type      тип вопроса
 * @param levelId   идентификатор уровня
 * @param levelCode код уровня
 * @param levelName название уровня
 */
public record PublicQuestionDetailsView(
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
