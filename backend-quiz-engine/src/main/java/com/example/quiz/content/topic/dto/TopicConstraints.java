package com.example.quiz.content.topic.dto;

/**
 * Ограничения полей тем, общие для DTO запросов
 */
public final class TopicConstraints {

    /**
     * Разрешённые символы слага: строчные латинские буквы, цифры, дефис и подчёркивание.
     */
    public static final String SLUG_REGEX = "[a-z0-9_-]+";

    /**
     * Сообщение для невалидного слага
     */
    public static final String SLUG_MESSAGE = "слаг должен содержать только строчные буквы, цифры, дефис и подчёркивание";

    private TopicConstraints() {
    }
}
