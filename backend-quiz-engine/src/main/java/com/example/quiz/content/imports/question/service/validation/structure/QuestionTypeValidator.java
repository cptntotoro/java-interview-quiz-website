package com.example.quiz.content.imports.question.service.validation.structure;

import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.entity.QuestionType;

/**
 * Валидатор импортируемого вопроса по типу
 */
public interface QuestionTypeValidator {

    /**
     * Получить тип вопроса, для которого применяется стратегия
     *
     * @return тип вопроса
     */
    QuestionType supportedType();

    /**
     * Проверить структуру ответа для вопроса указанного типа
     *
     * @param row строка импорта вопроса
     * @throws IllegalArgumentException если валидация не пройдена
     */
    void validate(QuestionImportRow row);
}
