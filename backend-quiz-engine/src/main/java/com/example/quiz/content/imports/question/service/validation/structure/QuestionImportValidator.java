package com.example.quiz.content.imports.question.service.validation.structure;

import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.entity.QuestionType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

/**
 * Валидатор импортируемого вопроса
 *
 * <p>Проверяет:
 * <ol>
 *   <li>Базовые поля: slug, topicSlug, question, levelCode</li>
 *   <li>Структуру ответа через паттерн Strategy — {@link QuestionTypeValidator}</li>
 * </ol>
 */
@Slf4j
@Component
public class QuestionImportValidator {

    private final Map<QuestionType, QuestionTypeValidator> validatorsByType;

    public QuestionImportValidator(
            EmptyStructureValidator emptyStructureValidator,
            OptionsBasedValidator optionsBasedValidator,
            MatchingPairsValidator matchingPairsValidator,
            OrderingValidator orderingValidator) {
        this.validatorsByType = buildValidatorsMap(
                emptyStructureValidator,
                optionsBasedValidator,
                matchingPairsValidator,
                orderingValidator
        );
    }

    /**
     * Создаёт карту стратегий валидации по типам вопросов.
     */
    private Map<QuestionType, QuestionTypeValidator> buildValidatorsMap(
            EmptyStructureValidator emptyStructureValidator,
            OptionsBasedValidator optionsBasedValidator,
            MatchingPairsValidator matchingPairsValidator,
            OrderingValidator orderingValidator) {

        Map<QuestionType, QuestionTypeValidator> validators = new EnumMap<>(QuestionType.class);

        validators.put(QuestionType.SELF_ASSESSMENT, emptyStructureValidator);
        validators.put(QuestionType.FREE_TEXT, emptyStructureValidator);
        validators.put(QuestionType.DEFINITION_TO_TERM, emptyStructureValidator);

        validators.put(QuestionType.SINGLE_CHOICE, optionsBasedValidator);
        validators.put(QuestionType.MULTIPLE_CHOICE, optionsBasedValidator);
        validators.put(QuestionType.TRUE_FALSE, optionsBasedValidator);
        validators.put(QuestionType.FIND_ERROR, optionsBasedValidator);

        validators.put(QuestionType.MATCHING, matchingPairsValidator);
        validators.put(QuestionType.ORDERING, orderingValidator);

        return validators;
    }

    /**
     * Валидирует строку импорта вопроса
     *
     * <p>Алгоритм:
     * <ol>
     *   <li>Проверка базовых полей (slug, topicSlug, question, levelCode)</li>
     *   <li>Поиск стратегии валидации по типу вопроса</li>
     *   <li>Вызов стратегии для валидации структуры ответа</li>
     * </ol>
     *
     * @param row строка импорта вопроса
     * @throws IllegalArgumentException если валидация не пройдена
     */
    public void validate(QuestionImportRow row) {
        try {
            validateBaseFields(row);
            validateStructure(row);
            log.debug("Вопрос slug='{}' прошёл валидацию", row.slug());
        } catch (IllegalArgumentException e) {
            log.warn("Вопрос slug='{}' не прошёл валидацию: {}", row.slug(), e.getMessage());
            throw e;
        }
    }

    /**
     * Проверяет обязательные базовые поля
     */
    private void validateBaseFields(QuestionImportRow row) {
        if (row.slug() == null || row.slug().isBlank()) {
            throw new IllegalArgumentException("Не указан slug");
        }

        if (row.topicSlug() == null || row.topicSlug().isBlank()) {
            throw new IllegalArgumentException("Не указана тема");
        }

        if (row.question() == null || row.question().isBlank()) {
            throw new IllegalArgumentException("Не указан текст вопроса");
        }

        if (row.levelCode() == null || row.levelCode().isBlank()) {
            throw new IllegalArgumentException("Не указан уровень");
        }
    }

    /**
     * Валидирует структуру ответа через стратегию
     */
    private void validateStructure(QuestionImportRow row) {
        QuestionTypeValidator validator = validatorsByType.get(row.type());

        if (validator == null) {
            throw new IllegalArgumentException("Неизвестный тип вопроса: " + row.type());
        }

        validator.validate(row);
    }
}
