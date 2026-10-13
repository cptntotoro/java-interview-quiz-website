package com.example.quiz.content.imports.topic.validation;

import com.example.quiz.content.imports.topic.model.TopicImportRow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Валидатор импортируемой темы
 *
 * <p>Проверяет slug, name, длину полей (slug ≤ 150, name ≤ 255)
 */
@Slf4j
@Component
public class TopicImportValidator {

    /**
     * Проверить строку импорта темы
     *
     * @param row строка импорта
     */
    public void validate(TopicImportRow row) {
        try {
            if (row.slug() == null || row.slug().isBlank()) {
                throw new IllegalArgumentException("Не указан slug");
            }

            if (row.name() == null || row.name().isBlank()) {
                throw new IllegalArgumentException("Не указано название темы");
            }

            if (row.slug().length() > 150) {
                throw new IllegalArgumentException("Slug не должен превышать 150 символов");
            }

            if (row.name().length() > 255) {
                throw new IllegalArgumentException("Название темы не должно превышать 255 символов");
            }

            log.debug("Тема slug='{}' прошла валидацию", row.slug());
        } catch (IllegalArgumentException e) {
            log.warn("Тема slug='{}' не прошла валидацию: {}", row.slug(), e.getMessage());
            throw e;
        }
    }
}
