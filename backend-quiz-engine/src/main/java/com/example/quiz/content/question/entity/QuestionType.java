package com.example.quiz.content.question.entity;

/**
 * Тип учебного вопроса
 *
 * <p>Возможности типа выражены предикатами, чтобы валидация и сохранение
 * структуры не дублировали перечисления всех типов в каждом switch
 */
public enum QuestionType {

    SELF_ASSESSMENT,
    FREE_TEXT,
    SINGLE_CHOICE,
    MULTIPLE_CHOICE,
    DEFINITION_TO_TERM,
    TRUE_FALSE,
    FIND_ERROR,
    MATCHING,
    ORDERING;

    /**
     * Использует ли тип варианты ответа
     *
     * @return true для типов с вариантами ответа
     */
    public boolean usesOptions() {
        return this == SINGLE_CHOICE || this == MULTIPLE_CHOICE
                || this == TRUE_FALSE || this == FIND_ERROR;
    }

    /**
     * Использует ли тип пары для сопоставления
     *
     * @return true для MATCHING
     */
    public boolean usesMatchingPairs() {
        return this == MATCHING;
    }

    /**
     * Использует ли тип элементы последовательности
     *
     * @return true для ORDERING
     */
    public boolean usesOrderItems() {
        return this == ORDERING;
    }

    /**
     * Требует ли тип текстовый эталонный ответ
     *
     * @return true для текстовых типов
     */
    public boolean requiresTextAnswer() {
        return !usesOptions() && !usesMatchingPairs() && !usesOrderItems();
    }
}
