package com.example.quiz.common.exception;

import java.util.UUID;

/**
 * Исключение «вопрос не найден»
 *
 * <p>Наследуется от {@link ResourceNotFoundException}, поэтому глобальный обработчик
 * возвращает клиенту 404, а не 500.
 */
public class QuestionNotFoundException extends ResourceNotFoundException {

    public QuestionNotFoundException(String slug) {
        super("Вопрос не найден. Слаг: " + slug);
    }

    public QuestionNotFoundException(UUID uuid) {
        super("Вопрос не найден. UUID: " + uuid);
    }
}
