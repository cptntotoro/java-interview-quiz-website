package com.example.quiz.content.topic.dto;

/**
 * Влияние архивации темы на публичный каталог.
 *
 * <p>Используется админкой для подтверждения перед каскадной архивацией.
 *
 * @param publishedTopics    сколько опубликованных тем будет скрыто
 * @param publishedQuestions сколько опубликованных вопросов будет скрыто
 */
// TODO: вот это я не поняла, это ведь может решать фронтенд: она имеет дерево тем и может посчитать, сколько вопросов и тем будет скрыто
public record TopicArchiveImpactResponse(
        long publishedTopics,
        long publishedQuestions
) {
}
