package com.example.quiz.content.question.service;

import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.MatchingPairImportData;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Правила валидации структуры вопроса
 *
 * <p>Независимый от Spring и типов DTO набор бизнес-правил для вопросов.
 * Используется как доменными сервисами (AdminQuestionService),
 * так и импортными валидаторами (QuestionImportValidator).
 *
 * <p>Покрывает все типы вопросов:
 * <ul>
 *   <li>SINGLE_CHOICE / MULTIPLE_CHOICE — варианты ответа</li>
 *   <li>MATCHING — пары для сопоставления</li>
 *   <li>ORDERING — элементы последовательности</li>
 *   <li>FREE_TEXT / SELF_ASSESSMENT / DEFINITION_TO_TERM — текстовый ответ</li>
 *   <li>TRUE_FALSE / FIND_ERROR — частные случаи вариантов ответа</li>
 * </ul>
 *
 * <p>Все методы бросают {@link IllegalArgumentException} при нарушении правил
 */
public final class QuestionValidationRules {

    private QuestionValidationRules() {
    }

    // ==================== Варианты ответа ====================

    /**
     * Валидация вариантов ответа для SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR
     *
     * <p>Проверяет:
     * <ul>
     *   <li>referenceAnswer должен быть пустым для структурированных вопросов</li>
     *   <li>Минимум 2 варианта ответа</li>
     *   <li>Все варианты непустые и уникальные</li>
     *   <li>Для TRUE_FALSE — ровно 2 варианта</li>
     * </ul>
     *
     * @param type            тип вопроса
     * @param referenceAnswer эталонный ответ (должен быть null/blank)
     * @param options         список текстов вариантов ответа
     * @throws IllegalArgumentException при нарушении правил
     */
    public static void validateOptions(
            QuestionType type,
            String referenceAnswer,
            List<String> options
    ) {
        if (referenceAnswer != null && !referenceAnswer.isBlank()) {
            throw new IllegalArgumentException("Для структурированного вопроса referenceAnswer должен быть пустым");
        }

        if (options == null || options.size() < 2) {
            throw new IllegalArgumentException("Для типа вопроса " + type + " необходимо минимум 2 варианта ответа");
        }

        if (type == QuestionType.TRUE_FALSE && options.size() != 2) {
            throw new IllegalArgumentException("Для TRUE_FALSE должно быть ровно 2 варианта ответа");
        }

        validateUniqueOptionTexts(options);
    }

    // ==================== Количество правильных вариантов ====================

    /**
     * Валидация количества правильных вариантов для SINGLE_CHOICE / TRUE_FALSE
     *
     * @param type         тип вопроса
     * @param correctCount количество отмеченных правильных вариантов
     * @throws IllegalArgumentException если количество != 1
     */
    public static void validateSingleCorrectCount(QuestionType type, long correctCount) {
        if (correctCount != 1) {
            throw new IllegalArgumentException("Для типа вопроса " + type + " должен быть ровно один правильный вариант");
        }
    }

    /**
     * Валидация количества правильных вариантов для MULTIPLE_CHOICE
     *
     * @param correctCount количество отмеченных правильных вариантов
     * @throws IllegalArgumentException если количество < 2
     */
    public static void validateMultipleCorrectCount(long correctCount) {
        if (correctCount < 2) {
            throw new IllegalArgumentException("Для MULTIPLE_CHOICE должно быть минимум 2 правильных варианта");
        }
    }

    /**
     * Валидация количества ошибочных вариантов для FIND_ERROR
     *
     * @param correctCount количество отмеченных ошибочных вариантов
     * @throws IllegalArgumentException если количество == 0
     */
    public static void validateFindErrorCount(long correctCount) {
        if (correctCount == 0) {
            throw new IllegalArgumentException("Для FIND_ERROR должен быть указан хотя бы один ошибочный вариант");
        }
    }

    // ==================== Валидация правильных вариантов (для импорта) ====================

    /**
     * Валидация правильных вариантов для SINGLE_CHOICE
     *
     * @param type           тип вопроса
     * @param correctOptions список индексов правильных вариантов
     * @throws IllegalArgumentException при нарушении правил
     */
    public static void validateSingleCorrect(QuestionType type, List<Integer> correctOptions) {
        if (correctOptions == null || correctOptions.size() != 1) {
            throw new IllegalArgumentException("Для типа вопроса " + type + " должен быть ровно один правильный вариант");
        }
        validateOptionIndexes(correctOptions, 1);
    }

    /**
     * Валидация правильных вариантов для MULTIPLE_CHOICE
     *
     * @param correctOptions список индексов правильных вариантов
     * @throws IllegalArgumentException при нарушении правил
     */
    public static void validateMultipleCorrect(List<Integer> correctOptions) {
        if (correctOptions == null || correctOptions.size() < 2) {
            throw new IllegalArgumentException("Для MULTIPLE_CHOICE должно быть минимум 2 правильных варианта");
        }
        validateOptionIndexes(correctOptions, 1);
    }

    /**
     * Валидация ошибочных вариантов для FIND_ERROR
     *
     * @param correctOptions список индексов ошибочных вариантов
     * @throws IllegalArgumentException при нарушении правил
     */
    public static void validateFindError(List<Integer> correctOptions) {
        if (correctOptions == null || correctOptions.isEmpty()) {
            throw new IllegalArgumentException("Для FIND_ERROR должен быть указан хотя бы один ошибочный вариант");
        }
        validateOptionIndexes(correctOptions, 1);
    }

    /**
     * Валидация индексов правильных вариантов
     *
     * @param correctOptions список индексов
     * @param minIndex       минимально допустимый индекс (обычно 1)
     * @throws IllegalArgumentException при нарушении правил
     */
    private static void validateOptionIndexes(List<Integer> correctOptions, int minIndex) {
        Set<Integer> uniqueIndexes = new HashSet<>(correctOptions);

        if (uniqueIndexes.size() != correctOptions.size()) {
            throw new IllegalArgumentException("Индексы правильных вариантов не должны повторяться");
        }

        for (Integer index : correctOptions) {
            if (index < minIndex || index > correctOptions.size()) {
                throw new IllegalArgumentException("Индекс правильного варианта выходит за пределы options");
            }
        }
    }

    // ==================== MATCHING ====================

    /**
     * Валидация пар для сопоставления (MATCHING)
     *
     * <p>Проверяет:
     * <ul>
     *   <li>referenceAnswer должен быть пустым</li>
     *   <li>Минимум 2 пары</li>
     *   <li>Все элементы непустые</li>
     *   <li>Левые и правые значения уникальны</li>
     * </ul>
     *
     * @param referenceAnswer эталонный ответ (должен быть null/blank)
     * @param matchingPairs   список пар
     * @throws IllegalArgumentException при нарушении правил
     */
    public static void validateMatching(String referenceAnswer, List<MatchingPairImportData> matchingPairs) {
        if (referenceAnswer != null && !referenceAnswer.isBlank()) {
            throw new IllegalArgumentException("Для MATCHING referenceAnswer должен быть пустым");
        }

        if (matchingPairs == null || matchingPairs.size() < 2) {
            throw new IllegalArgumentException("Для MATCHING необходимо минимум 2 пары");
        }

        Set<String> leftValues = new HashSet<>();
        Set<String> rightValues = new HashSet<>();

        for (int i = 0; i < matchingPairs.size(); i++) {
            var pair = matchingPairs.get(i);

            if (pair.left() == null || pair.left().isBlank()) {
                throw new IllegalArgumentException("Элемент matching_left пуст на позиции " + (i + 1));
            }

            if (pair.right() == null || pair.right().isBlank()) {
                throw new IllegalArgumentException("Элемент matching_right пуст на позиции " + (i + 1));
            }

            if (!leftValues.add(pair.left().trim())) {
                throw new IllegalArgumentException("Левые значения в MATCHING должны быть уникальными: " + pair.left());
            }

            if (!rightValues.add(pair.right().trim())) {
                throw new IllegalArgumentException("Правые значения в MATCHING должны быть уникальными: " + pair.right());
            }
        }
    }

    // ==================== ORDERING ====================

    /**
     * Валидация элементов последовательности (ORDERING)
     *
     * <p>Проверяет:
     * <ul>
     *   <li>referenceAnswer должен быть пустым</li>
     *   <li>Минимум 2 элемента</li>
     *   <li>Все элементы непустые и уникальные</li>
     * </ul>
     *
     * @param referenceAnswer эталонный ответ (должен быть null/blank)
     * @param orderingItems   элементы в правильном порядке
     * @throws IllegalArgumentException при нарушении правил
     */
    public static void validateOrdering(String referenceAnswer, List<String> orderingItems) {
        if (referenceAnswer != null && !referenceAnswer.isBlank()) {
            throw new IllegalArgumentException("Для ORDERING referenceAnswer должен быть пустым");
        }

        if (orderingItems == null || orderingItems.size() < 2) {
            throw new IllegalArgumentException("Для ORDERING необходимо минимум 2 элемента");
        }

        Set<String> values = new HashSet<>();

        for (int i = 0; i < orderingItems.size(); i++) {
            String item = orderingItems.get(i);
            if (item == null || item.isBlank()) {
                throw new IllegalArgumentException("Элемент ORDERING пуст на позиции " + (i + 1));
            }

            if (!values.add(item.trim())) {
                throw new IllegalArgumentException("Элементы ORDERING должны быть уникальными: " + item);
            }
        }
    }

    // ==================== TEXT ANSWER ====================

    /**
     * Валидация текстового ответа (FREE_TEXT, SELF_ASSESSMENT, DEFINITION_TO_TERM)
     *
     * <p>Проверяет, что referenceAnswer указан и не пуст
     *
     * @param referenceAnswer эталонный ответ (обязателен)
     * @throws IllegalArgumentException если referenceAnswer пуст
     */
    public static void validateTextAnswer(String referenceAnswer) {
        if (referenceAnswer == null || referenceAnswer.isBlank()) {
            throw new IllegalArgumentException("Для текстового вопроса необходимо указать referenceAnswer");
        }
    }

    // ==================== CROSS-FIELD VALIDATION (Admin API) ====================

    /**
     * Валидация cross-field правил для Admin API
     *
     * <p>Проверяет, что для данного типа вопроса используются только допустимые поля:
     * <ul>
     *   <li>Для option-based типов (SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR):
     *       matchingPairs и orderItems должны быть null/пустыми</li>
     *   <li>Для MATCHING: options, correctOptions и orderItems должны быть null/пустыми</li>
     *   <li>Для ORDERING: options, correctOptions и matchingPairs должны быть null/пустыми</li>
     *   <li>Для text-answer типов (FREE_TEXT, SELF_ASSESSMENT, DEFINITION_TO_TERM):
     *       все структурированные поля должны быть null/пустыми</li>
     * </ul>
     *
     * @param type          тип вопроса
     * @param options       варианты ответа
     * @param matchingPairs пары для сопоставления
     * @param orderItems    элементы последовательности
     * @throws IllegalArgumentException при нарушении правил
     */
    public static void validateCrossFields(QuestionType type, List<?> options, List<?> matchingPairs, List<?> orderItems) {
        switch (type) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR ->
                    validateOptionBasedCrossFields(matchingPairs, orderItems);

            case MATCHING -> validateMatchingCrossFields(options, orderItems);

            case ORDERING -> validateOrderingCrossFields(options, matchingPairs);

            case FREE_TEXT, SELF_ASSESSMENT, DEFINITION_TO_TERM ->
                    validateTextAnswerCrossFields(options, matchingPairs, orderItems);
        }
    }

    /**
     * Проверяет, что для option-based типов нет mismatched полей
     */
    private static void validateOptionBasedCrossFields(List<?> matchingPairs, List<?> orderItems) {
        if (hasValues(matchingPairs)) {
            throw new IllegalArgumentException("Для option-based вопросов недопустимы matchingPairs");
        }
        if (hasValues(orderItems)) {
            throw new IllegalArgumentException("Для option-based вопросов недопустимы orderItems");
        }
    }

    /**
     * Проверяет, что для MATCHING нет mismatched полей
     */
    private static void validateMatchingCrossFields(List<?> options, List<?> orderItems) {
        if (hasValues(options)) {
            throw new IllegalArgumentException("Для MATCHING недопустимы options");
        }
        if (hasValues(orderItems)) {
            throw new IllegalArgumentException("Для MATCHING недопустимы orderItems");
        }
    }

    /**
     * Проверяет, что для ORDERING нет mismatched полей
     */
    private static void validateOrderingCrossFields(List<?> options, List<?> matchingPairs) {
        if (hasValues(options)) {
            throw new IllegalArgumentException("Для ORDERING недопустимы options");
        }
        if (hasValues(matchingPairs)) {
            throw new IllegalArgumentException("Для ORDERING недопустимы matchingPairs");
        }
    }

    /**
     * Проверяет, что для text-answer типов нет структурированных полей
     */
    private static void validateTextAnswerCrossFields(List<?> options, List<?> matchingPairs, List<?> orderItems) {
        if (hasValues(options)) {
            throw new IllegalArgumentException("Для текстовых вопросов недопустимы options");
        }
        if (hasValues(matchingPairs)) {
            throw new IllegalArgumentException("Для текстовых вопросов недопустимы matchingPairs");
        }
        if (hasValues(orderItems)) {
            throw new IllegalArgumentException("Для текстовых вопросов недопустимы orderItems");
        }
    }

    /**
     * Проверяет, что список не null и не пуст
     */
    private static boolean hasValues(List<?> values) {
        return values != null && !values.isEmpty();
    }

    // ==================== Вспомогательные методы ====================

    /**
     * Проверить уникальность текстов вариантов
     */
    private static void validateUniqueOptionTexts(List<String> options) {
        Set<String> texts = new HashSet<>();

        for (String option : options) {
            if (option == null || option.isBlank()) {
                throw new IllegalArgumentException("Варианты ответа не должны быть пустыми");
            }

            if (!texts.add(option.trim())) {
                throw new IllegalArgumentException("Варианты ответа должны быть уникальными: " + option);
            }
        }
    }
}
